# Publishing to Maven Central with GitHub Actions

Once this is set up, publishing a GitHub release publishes the same version to Maven Central.
Users then need **no** `<repositories>` block and **no** GitHub token, only the dependency.

```
set version in pom.xml → commit → tag → create GitHub release
                                              │
                    .github/workflows/publish-central.yml
                    build → test → sign → upload → Maven Central
```

Publishing goes through the **Sonatype Central Portal** (https://central.sonatype.com). The old
OSSRH / `oss.sonatype.org` flow was shut down in 2025, so tutorials that mention
`nexus-staging-maven-plugin` no longer apply.

> For releases to GitHub Packages, see [DEPLOY.md](DEPLOY.md).

Official references:
[Central Portal guide](https://central.sonatype.org/publish/publish-portal-guide/) ·
[Maven plugin guide](https://central.sonatype.org/publish/publish-portal-maven/) ·
[Requirements](https://central.sonatype.org/publish/requirements/) ·
[setup-java Maven publishing](https://github.com/actions/setup-java/blob/main/docs/advanced-usage.md#publishing-using-apache-maven)

## What's already in the project

| Requirement | Where |
|---|---|
| `name`, `description`, `url`, `scm`, `licenses`, `developers` | `pom.xml` |
| `-sources.jar`, `-javadoc.jar`, GPG signatures, upload to the portal | `central` profile in `pom.xml` |
| Build and publish on every GitHub release | `.github/workflows/publish-central.yml` |

> **License:** `pom.xml` declares **Apache-2.0**, the usual choice for Spring libraries. If you
> want a different one, change `<licenses>` before the first release. Also add a `LICENSE` file:
> on GitHub, **Add file → Create new file**, name it `LICENSE`, then **Choose a license template**.

## One-time setup

### 1. Create a Central Portal account

Sign up at https://central.sonatype.com. Signing in **with GitHub** is the easiest option.

### 2. Verify the namespace (groupId)

Maven Central must know you own the `groupId` `com.mcharolabs`.

1. Portal → **Namespaces → Add Namespace** → `com.mcharolabs`.
2. The portal shows a verification key. Add it as a DNS **TXT** record on the domain `mcharolabs.com`.
3. Click **Verify**. DNS can take a while to update.

If you don't own `mcharolabs.com`, use `io.github.mcharolabs` instead, which you can verify with
your GitHub account. Change `<groupId>` in `pom.xml` to match. This changes the coordinates
existing users depend on.

### 3. Create a publishing token

Portal → your account → **View Account → Generate User Token**. You get a **username** and a
**password**. Both are random strings, not your login. Keep the page open for step 5.

### 4. Create a GPG signing key

Maven Central rejects files that aren't signed. Run on your Mac:

```bash
brew install gnupg
gpg --full-generate-key          # ECC (ed25519), your name and email, a strong passphrase
gpg --list-secret-keys --keyid-format=long
# sec   ed25519/ABCDEF1234567890 ...      <- ABCDEF1234567890 is your key id

# Publish the PUBLIC key so Maven Central can check signatures
gpg --keyserver keyserver.ubuntu.com --send-keys ABCDEF1234567890
gpg --keyserver keys.openpgp.org --send-keys ABCDEF1234567890   # then confirm the email it sends

# Copy the PRIVATE key for the GitHub secret in step 5
gpg --armor --export-secret-keys ABCDEF1234567890 | pbcopy
```

Keep a backup of the private key in a password manager, and **never commit it**.

### 5. Add the repository secrets

On GitHub: **McharoLabs/spring-cache → Settings → Secrets and variables → Actions → New repository secret**.

| Secret name | Value |
|---|---|
| `CENTRAL_TOKEN_USERNAME` | token username from step 3 |
| `CENTRAL_TOKEN_PASSWORD` | token password from step 3 |
| `MAVEN_GPG_KEY` | the private key you copied in step 4 (the whole `-----BEGIN PGP PRIVATE KEY BLOCK-----` text) |
| `MAVEN_GPG_PASSPHRASE` | the passphrase of that key |

The names must match exactly; the workflow reads them by name.

### 6. Optional: require approval before publishing

The workflow runs in a GitHub environment called `maven-central`. To have GitHub ask you
before every publish: **Settings → Environments → maven-central → Required reviewers** → add yourself.

## Publishing a release

### 1. Set the version and test

```bash
cd ~/projects/spring/spring-cache
git checkout main && git pull
mvn versions:set -DnewVersion=0.2.0 -DgenerateBackupPoms=false
mvn clean verify
```

The version must not end in `-SNAPSHOT`; the workflow refuses to publish one.

### 2. Commit, tag and push

```bash
git commit -am "release: 0.2.0"
git tag -a v0.2.0 -m "spring-cache 0.2.0"
git push origin main v0.2.0
```

The tag must be `v` + the pom version, or the workflow stops.

### 3. Create the GitHub release

1. Open https://github.com/McharoLabs/spring-cache/releases/new
2. Pick the tag `v0.2.0`, click **Generate release notes**, and edit them.
3. **Publish release**.

This starts **Publish to Maven Central** under the repository's **Actions** tab. It builds, runs
the tests, signs everything, uploads it and releases it. It usually shows on
https://central.sonatype.com/artifact/com.mcharolabs/spring-cache within 30 minutes.

**A version on Maven Central can never be changed or deleted.** If something is wrong, release a new version.

### 4. Move on to the next SNAPSHOT

```bash
mvn versions:set -DnewVersion=0.2.1-SNAPSHOT -DgenerateBackupPoms=false
git commit -am "chore: start 0.2.1-SNAPSHOT" && git push
```

## Your first publish: try it without releasing

For the first run, use the manual trigger, which uploads and validates but doesn't release:

1. **Actions → Publish to Maven Central → Run workflow**, leave **auto-publish** unticked.
2. When it's green, open https://central.sonatype.com/publishing/deployments. The deployment should be **VALIDATED**.
3. Click **Publish** to release it, or **Drop** to throw it away and try again with the same version.

## Local dry run (no upload)

```bash
mvn -Pcentral -Dgpg.skip clean verify
ls target/*.jar     # main, -sources and -javadoc jars
```

## Updating the README after the first release

Remove the GitHub Packages `<repositories>` block and token instructions from the README
installation section. With Maven Central, the dependency alone is enough:

```xml
<dependency>
  <groupId>com.mcharolabs</groupId>
  <artifactId>spring-cache</artifactId>
  <version>0.2.0</version>
</dependency>
```

## Troubleshooting

| Problem | Fix |
|---|---|
| `401` on upload | Use the **user token** from the portal (step 3), not your login. Check the secret names. |
| "Namespace not verified" | Finish step 2. The `groupId` must be a verified namespace or under one. |
| "Invalid signature" / "key not found" | Public key not on a key server yet (step 4), or the keys.openpgp.org email not confirmed. |
| `gpg: no secret key` / signing fails in CI | `MAVEN_GPG_KEY` must be the full armored **private** key, including the BEGIN/END lines. |
| "Release tag does not match pom version" | Tag `vX.Y.Z` must equal `<version>X.Y.Z</version>`. Fix the pom or the tag. |
| Deployment stuck in PUBLISHING | Normal for a few minutes. Check the portal's Deployments page. |
