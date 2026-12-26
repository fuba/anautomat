# Beta releases

For each completed app feature or fix, publish a beta as part of the same task unless the user asks to skip publication. Group related changes into one release. Leave the stable channel unchanged.

1. Check the latest remote tags and releases. Choose the next unused beta tag. Update the default version in `scripts/build.ps1`, advance the future-version fixtures in `scripts/prepare-update-tests.ps1` and `tests/device/src/dev/androiduse/DeviceTests.java`, and update `.github/release-notes.md`.
2. Run the relevant tests. Commit the intended changes and push the branch and annotated beta tag together. The existing Release workflow checks, signs and publishes the APK.
3. Monitor the workflow through publication. Verify the downloaded APK's version, signing certificate, checksum and build attestation. Check the stable and beta update selections and share the release and APK links.
