# Make a release

A release is an APK on a GitHub release, signed by CI. Nobody signs on a laptop. The tag is `vMAJOR.MINOR.PATCH`,
the same as `metron.versionName` in `gradle.properties` with a `v` in front. `metron.versionCode` below it is
MAJOR*10000 + MINOR*100 + PATCH, so 0.1.0 is 100; the build fails when the two do not match.

## How it works

Publishing a GitHub release, pre-release or full, starts `.github/workflows/release.yml`. It:

1. fails unless the tag equals `v` plus `metron.versionName`;
2. decodes the keystore from the repository secrets into the runner's temp folder and builds with `make release`,
   which runs `tools/check-release.sh` against the certificate fingerprint in `tools/release-cert-sha256.txt`: a
   wrong or debug key fails the build;
3. removes the keystore.

A second job runs `make test` and `make lint` on the tag beside it. Only when both passed, a third job, the only one
that may write, attaches `metron-VERSION.apk` and `metron-VERSION.apk.sha256` to the release.

To run it again for an existing release (for example after a failed run), start the workflow **release** by hand
and enter the tag; it replaces the assets.

## Key and secrets

- Repository secrets: `METRON_KEYSTORE_BASE64` (PKCS12 keystore, base64), `METRON_KEYSTORE_PASSWORD`,
  `METRON_KEY_PASSWORD`, `METRON_KEY_ALIAS`. Locally the build reads `METRON_KEYSTORE` (the file) and the same
  password and alias variables without `_BASE64`.
- The owner creates the key and keeps the backup offline. Losing the key means users must uninstall before they
  can update, and lose their history.
- `tools/release-cert-sha256.txt` holds the SHA-256 of the release certificate, one line; `make release` and CI
  compare against it. `"$ANDROID_HOME"/build-tools/36.0.0/apksigner verify --print-certs APK` prints the value of an
  APK.
- Changing the key changes this value and breaks updates for everyone: do not.

## Make a release

1. On `master`, run `make check`. With a phone connected and unlocked, also run `make probe`.
2. Set `metron.versionName` and `metron.versionCode` in `gradle.properties` (Semantic Versioning) and give the top block
   of `CHANGELOG.md` that version and the date. Write the same changes for the stores, at most 500 characters, to
   `fastlane/metadata/android/en-US/changelogs/CODE.txt` and `de-DE/changelogs/CODE.txt`. Commit this as
   `Release X.Y.Z` and push to `master`.
3. With that release commit checked out, create the release; this puts the tag on it and starts the workflow. Add
   `--prerelease` for a test release:

   ```sh
   gh release create vX.Y.Z --target "$(git rev-parse HEAD)" --title X.Y.Z --notes-file notes.md
   git fetch --tags
   gh run list -R Weegee/metron -w release.yml -L 1
   ```

   `notes.md` holds the CHANGELOG block of this version. Repeat the last command until the run shows `completed`
   and `success`.
4. Download the assets and check the checksum and the certificate:

   ```sh
   gh release download vX.Y.Z -R Weegee/metron -p 'metron-*' -D check
   (cd check && sha256sum -c metron-*.apk.sha256)
   "$ANDROID_HOME"/build-tools/36.0.0/apksigner verify --print-certs check/metron-*.apk | grep 'SHA-256'
   ```

   The digest must equal `tools/release-cert-sha256.txt`.
5. Install the APK over the previous version and open it on the phone.

A tag is not reused: after a failed release use a new version. To promote a pre-release that went well, run
`gh release edit vX.Y.Z --prerelease=false`; the workflow does not run again.

## Without GitHub's machines

The same workflow can run on a machine of the owner with `p94-runner` (package `p94-client`), each job in a throwaway
VM; the keys stay repository secrets. The repository is public, so `p94-runner` refuses a run unless all of this holds:

- the owner started it, by publishing the release or by starting **release** by hand;
- its workflow is `release.yml` and its commit is on `master`;
- every workflow of outside contributors waits for approval. Set this once:

```sh
gh api -X PUT repos/Weegee/metron/actions/permissions/fork-pr-contributor-approval -f approval_policy=all_external_contributors
```

A start by hand builds the tag you enter, which `p94-runner` does not see: enter only a tag of a commit on `master`.

Set the variable before step 3, then work on the run; delete the variable to go back.

```sh
gh variable set P94_RUNNER -R Weegee/metron --body on
p94-runner run Weegee/metron RUN
gh variable delete P94_RUNNER -R Weegee/metron
```

## Obtainium

The badge in the README adds Metron with these settings through an Obtainium app link
(`https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/<URL-encoded JSON>`; the JSON holds `id`, `url`,
`author`, `name` and `additionalSettings` as a JSON string). By hand: add the source
`https://github.com/Weegee/metron`, then set in the app's settings:

- **Filter links by regex**: `metron-.*\.apk$` (`apkFilterRegEx`), so the checksum file is ignored.
- **Include prereleases**: off; on only to try a test build.
- The version comes from the tag `vX.Y.Z`; no extra pattern is needed.

Checked by hand with v0.1.0 on 2026-12-22: Obtainium found `metron-0.1.0.apk` and installed it. The badge link is
not tested yet.

## When the release build breaks

R8 shrinks the release build. `make release-smoke` builds it with the debug key and runs `tools/check-release.sh`,
so a break shows before a tag. Rules for what only reflection reaches go into `app/proguard-rules.pro`.
