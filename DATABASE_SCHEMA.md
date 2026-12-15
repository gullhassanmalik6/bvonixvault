# Database schema

## What the app stores today

The app does not use the Room schema below. Records, categories, document metadata and backup history are stored by `VaultRepository` in one encrypted file, `noBackupFilesDir/vault-data/vault.svdb`.

- Layout: magic `SVDB` | version byte | 12-byte nonce | AES-256-GCM ciphertext and tag. The magic and version are authenticated as associated data.
- The key is the random 256-bit database key that the master password unwraps. It exists in memory only while the vault is unlocked.
- The plaintext is a hand-written binary encoding (`VaultSnapshotCodec`) with bounded reads. A damaged file raises `VaultDataCorruptException` and is never partly loaded.
- Writes go to a temporary file, are synced, then replace the old file atomically. A failed write leaves the previous file untouched.
- Each document is its own AES-256-GCM file under `vault-data/documents/` with a random 32-character hex name. The name is the associated data, so a copied file under another name does not open.
- Codec version 2 adds, per document, an optional thumbnail file name and a video length in milliseconds. Version 1 data still opens, with no thumbnail and a length of 0.
- A photo or video also gets a small JPEG thumbnail (about 320 px) stored the same way, as its own encrypted file. The gallery grid decrypts only these, never whole files. Deleting a document deletes both files.
- Because the whole file is encrypted, the "sensitive" flag on a field only controls masking in the UI.
- Backups (`.svbackup`) are encrypted with a key derived from a passphrase by Argon2id. Version 1 holds categories and records only. Version 2 is written when the user ticks "Include photos and videos". It is a sequence of separately encrypted chunks: the snapshot, then a file chunk and a thumbnail chunk per photo or video, then an end marker. Each chunk's associated data is the header, its kind and its position, so a reordered, dropped or cut-short backup is rejected. Documents and backup history are never included.

The Room schema and the SQLCipher dependency remain in the project but are unused. Everything below describes that unused design.

---

Schema version 1 is declared in `VaultDatabase`. Room exports the schema to `app/schemas` when the database annotation processor runs. The application does not open this database yet. No migration exists, and none should be destructive.

Room does not provide encryption. The file will be opened with SQLCipher. Until that open path is connected, this schema is a compiled contract, not a place where user records are saved.

## Encryption boundary

| Column | At rest, once SQLCipher is connected | Extra AES-GCM |
| --- | --- | --- |
| Category name and description | Ciphertext inside the database file | No. These are structural labels. |
| Record title | Ciphertext inside the database file | No, so search can use SQL. Titles are sensitive if the user types a secret into them. |
| `plain_value` | Ciphertext inside the database file | No. Repository must leave this null when `is_sensitive` is true. |
| `cipher_value` and `cipher_nonce` | Ciphertext inside the database file | Yes. Password and secret fields are encrypted again before insert. |
| Attachment bytes | Not in SQLite. Separate AES-GCM file with a random storage name. | Yes. The nonce is a column. The file key will live in this database, not in the export header as a raw Keystore key. |

A second field cipher does not help an attacker who already has the unlocked SQLCipher key and the data key in memory. It does mean a bug that prints a row does not print a password, and a future logical export of rows is not automatically plaintext. Search will not match sensitive field values. That is intentional.

Indexing title inside SQLCipher is acceptable. Indexing a password is not.

## Tables

### vault_category

| Column | Type | Notes |
| --- | --- | --- |
| id | TEXT primary key | UUID string |
| name | TEXT | |
| description | TEXT | Shown in the category list |
| sort_order | INTEGER | Indexed |
| is_default | INTEGER | Default categories can be renamed. Deleting a default category will require confirmation when that UI exists. |
| created_at, updated_at | INTEGER | Epoch millis |

### vault_record

| Column | Type | Notes |
| --- | --- | --- |
| id | TEXT primary key | |
| category_id | TEXT | Foreign key to `vault_category.id`, `ON DELETE CASCADE`, indexed |
| title | TEXT | |
| is_pinned | INTEGER | Indexed |
| created_at, updated_at | INTEGER | |
| content_schema_version | INTEGER | Payload shape, independent of the Room version |

### record_field

| Column | Type | Notes |
| --- | --- | --- |
| id | TEXT primary key | |
| record_id | TEXT | Foreign key, cascade delete, indexed |
| label | TEXT | |
| field_type | TEXT | `TEXT`, `MULTILINE`, `PASSWORD`, `DATE`, `URL`, `SECRET` |
| sort_order | INTEGER | |
| is_sensitive | INTEGER | UI mask and encryption flag |
| plain_value | TEXT nullable | Non-sensitive values only |
| cipher_value | BLOB nullable | AES-GCM ciphertext including tag |
| cipher_nonce | BLOB nullable | 12 bytes |

The repository, not a SQL check, will enforce that a sensitive field has ciphertext and a null plain value. SQLite checks can be added in the first migration if we need the database to reject a bad row by itself.

### secure_attachment

| Column | Type | Notes |
| --- | --- | --- |
| id | TEXT primary key | |
| record_id | TEXT | Foreign key, cascade delete, indexed |
| display_name | TEXT | User-facing name. The on-disk name is `storage_name`. |
| mime_type | TEXT | |
| storage_name | TEXT | Random, not derived from the display name |
| nonce | BLOB | |
| size_bytes | INTEGER | Ciphertext size |
| created_at | INTEGER | |

### backup_metadata

| Column | Type | Notes |
| --- | --- | --- |
| id | TEXT primary key | |
| created_at | INTEGER | |
| destination | TEXT | `local` or `drive`. Not a token. |
| size_bytes | INTEGER | |
| verification_status | TEXT | `verified` only after the destination write is confirmed |
| format_version | INTEGER | |

Non-secret preferences (theme, screen capture) are not in Room. They must be readable before the database key is unwrapped, and they are not secrets. They live in DataStore.

## Transactions

Create and update of a record plus its fields must be one Room write transaction when persistence is added. Delete cascades from category to records to fields and attachment rows. Attachment files must be deleted in the same operation's `finally` path if the transaction commits, and left alone if it rolls back. A failed import must not commit.

## Seed categories

The six default categories are described in `DefaultCategories` and on the My Vault screen. They are not inserted, because inserting them would open or create a database this build does not encrypt yet. The screen says they are not stored.


## Set-aside vaults

"Forgot password? Start over" does not delete the vault. It moves `noBackupFilesDir/vault-key` and `noBackupFilesDir/vault-data` into `noBackupFilesDir/set-aside/slot-N/` (N is 1 to 5) together with `set-aside-at.txt`, the time it was set aside. The files stay encrypted and are unchanged. A password that opens one of them swaps it back, and the vault that was live takes its slot. Deleting a slot is allowed only from an unlocked vault and only 7 days after it was set aside. The time check uses the phone's clock, so it can be bypassed by changing the date.

## Recovery key file

`noBackupFilesDir/vault-key/recovery-key.bin` has the same layout as `vault-key.bin` and wraps the same random database key under a key derived (Argon2id) from the recovery code. Making a new code replaces the file. The file moves with the vault into a set-aside slot. The code itself is never stored.

## Fingerprint key file

`noBackupFilesDir/vault-key/biometric-key.bin` holds the database key wrapped with AES-256-GCM by a key in the Android Keystore (alias `secure_vault_biometric_wrap`). That Keystore key needs a strong biometric check for every use and is invalidated when a fingerprint is added to the phone. File layout: iv length (1 byte), iv, ciphertext and tag. The file is dropped when a vault is set aside or swapped, and when all data is cleared. It is not part of any backup.
