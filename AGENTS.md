# Instructions for code agents

This repository follows the Secure Development Requirements for Libraries, version 0.11 (draft).
Read these documents at that version before you change anything, and apply them to every change:

- [01 Requirements](https://github.com/dhakehurst/requirements-secure-development/blob/4853791e1a81023457cd56f3506780c380dfdddf/libraries/01-requirements.md)
- [02 Guidance for code agents](https://github.com/dhakehurst/requirements-secure-development/blob/4853791e1a81023457cd56f3506780c380dfdddf/libraries/02-agent-guidance.md)
- [A1 Kotlin and Gradle annex](https://github.com/dhakehurst/requirements-secure-development/blob/4853791e1a81023457cd56f3506780c380dfdddf/libraries/A1-kotlin-multiplatform-annex.md)

Read them there, or fetch them into your scratch area. Never commit a copy of them to this repository.
Where these instructions and the person who owns the repository differ, ask the person.

## Branches and changes

- `master` holds the latest release. Development happens on `inwork-<version>` (for example
  `inwork-2.4.10`), where the version is a SNAPSHOT.
- Make every change on its own branch, with a pull request into the `inwork-<version>` branch.
  Never push to `master` or to an `inwork-<version>` branch directly.
- A separate agent session, not the one that wrote the change, reviews every pull request
  (document 02, section 3). The review record is a comment on the pull request that names the
  reviewer and lists each finding and how it was answered.
- Merge an `inwork` pull request only when CI is green on its current head, it is up to date with its
  base, and its review record is posted. The pull request from `inwork-<version>` into `master` is
  made for a release, and the owner reviews and merges it. The owner also approves every change to
  CI workflows, publishing or signing configuration, and these instruction files before it reaches
  `master`.
- Never change repository, CI or registry settings, start or publish a release, or publish an
  advisory (AGT-05). Propose them to the owner instead.
- Never disable, skip or weaken a test, a check or the verification files to make a change pass
  (AGT-06). If a check cannot be made to pass, report it.
- Everything written here is public: code, comments, commit messages, pull request texts and issue
  comments. Never name the projects, products or organisations that use these libraries, or any
  other private context (GOV-09, GOV-10, AGT-18). Questions for the owner do not go in pull request
  descriptions.

## Building

See [README.md](README.md#building). The build needs JDK 17. Dependencies are locked and verified: after
any change to a dependency or plug-in version, regenerate the lock files and the verification data with
the commands in the README, in that order, and check the diff of `gradle/verification-metadata.xml`.

- Run the sha256 pass with `--refresh-dependencies` first, then the `sha256,pgp --export-keys` pass,
  then `gradle/scripts/pin-trusted-keys.py`. A pgp pass alone writes no checksum for artefacts that a
  trusted key covers, and those then fail on a fresh CI runner.
- An artefact signed by a key that is in the keyring but not trusted for that artefact fails even
  with a checksum: trust the key for that exact version.
- Gradle never removes entries: delete those of versions no longer used by hand.
- A new advisory found by the OSV scan is fixed by moving to a fixed version where one exists.
  Otherwise ask the owner, and record an accepted assessment, with its reason, in `osv-scanner.toml`.
