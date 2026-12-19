# Priority Mode V5.2.8

## Backup and restore

Open Settings and choose **Export backup** to save a password-protected `.pmbackup` file. Use a password of at least 8 characters and keep it safe; it is required to restore the backup.

On the old phone/version, export a backup first. Install V5.2.8, choose **Restore backup**, select the older backup file and enter its password if requested. V5.2.8 accepts the previous Priority Mode backup v1/v2 formats and the new v3 format.

Restore replaces matching data; it does not merge two sets of tasks. The restore operation validates the file before applying changes. The online assistant API key is not included because it is protected by a device-bound Android Keystore key and cannot be transferred as ordinary backup data. Re-enter that key on the new installation if needed.

## Development installation

Use `PriorityMode-V5.2.8-debug.apk` from the GitHub Release. It is signed with the standard Android debug certificate, not the permanent production upload key. If Android/Play Protect blocks the APK, do not disable device protection; capture the exact warning and build logs for investigation. Play Protect decisions cannot be guaranteed by this source build.

Package: `com.photoai.prioritymode`  
Version: `5.2.8` (code 528)
