# Opening a recovery file

When PaiSeN cannot open its ledger, **Export the file** on the recovery screen shares `paisen-unopened.db.enc`. It is
the ledger's SQLite file, locked with the password the person chose. PaiSeN cannot import it. After **Start fresh**,
**Settings › Safety and privacy › Old ledger** shares the same file.

You need the file, its password, and a computer with OpenSSL. macOS has it, and so do most Linux systems.

```bash
openssl enc -d -aes-256-cbc -md sha256 -pbkdf2 -iter 600000 -in paisen-unopened.db.enc -out paisen-unopened.db
```

It asks for the password. "bad decrypt" means the password is wrong or the file is damaged.

The result opens in any SQLite tool:

```bash
sqlite3 paisen-unopened.db ".tables"
```

It holds every amount, name and note. Delete both files when you are done.
