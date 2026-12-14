# Security and privacy

TutorialUs processes recordings on the device.
Android screen sharing can include sensitive information such as notifications or account details.
Prefer sharing a single app and review all exported files before distributing them.
Deleting a recording from the library leaves independently exported copies in Downloads.

## Reporting an issue

Report suspected security issues privately to the repository owner.
If private vulnerability reporting is enabled on GitHub, use the Security tab.
Include the app version, Android version, reproduction steps, expected behavior, and observed impact.
Use synthetic or redacted examples.
Keep private recordings, signing keys, account identifiers, and raw device logs out of public issues.

## Development

Keep keystores and credentials outside the repository.
The local development key uses a conventional test password and must never sign a public release.
Review any changes to downloaded dependencies and their pinned hashes together.
Run `app/verify.ps1` after building and check permission changes before distribution.
