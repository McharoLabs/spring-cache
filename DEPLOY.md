# Releasing a new version to GitHub Packages

This is how to cut a release of `com.mcharolabs:spring-cache` and publish it to
[GitHub Packages](https://github.com/McharoLabs/spring-cache/packages), which is where
`distributionManagement` in `pom.xml` points today.

> For publishing to Maven Central (so people can use the library without any GitHub token),
> see [PUBLISH_MAVEN_CENTRAL.md](PUBLISH_MAVEN_CENTRAL.md).

## Quick deploy

Once the one-time setup below is done, publishing is a single command:

```bash
cd ~/projects/spring/spring-cache
mvn clean deploy
```

It builds, runs all tests and uploads the jar and pom to GitHub Packages. The full release
checklist (version, tag, GitHub release) is further down.

If it fails with **`401 Unauthorized`**, Maven reached GitHub but did not send a valid token.
Go through [Fixing 401 Unauthorized](#fixing-401-unauthorized).

## Versioning rules

The project uses [Semantic Versioning](https://semver.org): `MAJOR.MINOR.PATCH`.

| Change | Bump | Example |
|---|---|---|
| Bug fix, no API change | PATCH | `0.1.0` → `0.1.1` |
| New feature, old code still compiles | MINOR | `0.1.1` → `0.2.0` |
| Renamed/removed class or method, changed behaviour | MAJOR (MINOR while still `0.x`) | `0.2.0` → `0.3.0`, or `1.4.2` → `2.0.0` |

A published version can never be replaced. If a release is broken, publish a new patch version.

## One-time setup

### 1. Create a classic GitHub token

GitHub Packages for Maven **only accepts classic tokens**. Fine-grained tokens (`github_pat_...`)
always get `401`.

1. Open https://github.com/settings/tokens/new (**Settings → Developer settings → Personal access
   tokens → Tokens (classic) → Generate new token (classic)**).
2. Tick **`write:packages`** (this also ticks `read:packages`). Tick **`repo`** too if
   `McharoLabs/spring-cache` is private.
3. Set an expiry, click **Generate token** and copy it (it starts with `ghp_`).
4. If the `McharoLabs` organization uses SAML single sign-on: on the token list, click
   **Configure SSO → Authorize** next to `McharoLabs`.

Your GitHub account also needs **write** access to the `McharoLabs/spring-cache` repository.

### 2. Tell Maven to use the token

Create or edit `~/.m2/settings.xml` (on your machine only, never in the repository):

```xml
<settings>
  <servers>
    <server>
      <!-- must be exactly "github": it matches <distributionManagement><repository><id> in pom.xml -->
      <id>github</id>
      <username>${env.GITHUB_ACTOR}</username>
      <password>${env.GITHUB_TOKEN}</password>
    </server>
  </servers>
</settings>
```

If the file already exists, add the `<server>` inside the existing `<servers>`; don't create a
second `<settings>` or `<servers>` element.

Put your GitHub username and the token in `~/.zshrc`, so neither is stored in the XML. These are
the same variable names GitHub Actions uses, so the same `settings.xml` works locally and in CI:

```bash
export GITHUB_ACTOR=your-github-username
export GITHUB_TOKEN=ghp_xxxxxxxxxxxxxxxxxxxx
```

Then **open a new terminal** (or run `source ~/.zshrc`). IntelliJ's terminal and Maven runner only
see the new variable after you restart IntelliJ.

### 3. Check the token before deploying

```bash
# 1. Are both variables set in this terminal? (prints only the first 4 characters of the token)
echo "$GITHUB_ACTOR"                # expect: your GitHub username
echo "${GITHUB_TOKEN:0:4}"          # expect: ghp_

# 2. Is the token valid, and does it have write:packages?
curl -sI -H "Authorization: Bearer $GITHUB_TOKEN" https://api.github.com/user | grep -i x-oauth-scopes
# expect a line containing: write:packages
```

If both look right, `mvn clean deploy` will authenticate.

## Releasing a version

The example releases `0.1.0` and then moves on to `0.1.1-SNAPSHOT`.

### 1. Start from a clean, up-to-date `main`

```bash
cd ~/projects/spring/spring-cache
git checkout main
git pull
git status            # must say "nothing to commit, working tree clean"
```

### 2. Set the release version

```bash
mvn versions:set -DnewVersion=0.1.0 -DgenerateBackupPoms=false
```

(or edit `<version>` in `pom.xml` by hand). Update the version in the `README.md` installation
snippet too, and add any upgrade notes to the README.

### 3. Build, test and scan

```bash
mvn clean verify                 # compiles and runs all tests (start Docker for the Redis test)
mvn -Psecurity verify            # optional but recommended: CVE scan, needs NVD_API_KEY
```

Do not continue if anything fails.

### 4. Commit and tag

```bash
git add pom.xml README.md
git commit -m "release: 0.1.0"
git tag -a v0.1.0 -m "spring-cache 0.1.0"
```

### 5. Publish the package

```bash
mvn clean deploy
```

Maven builds the jar again, runs the tests and uploads it to GitHub Packages. You should see
`BUILD SUCCESS` and `Uploaded to github: https://maven.pkg.github.com/...`.

### 6. Push the commit and tag

```bash
git push origin main
git push origin v0.1.0
```

### 7. Create the GitHub release

1. Open https://github.com/McharoLabs/spring-cache/releases/new
2. Choose the tag `v0.1.0`.
3. Click **Generate release notes**, edit them, and list any breaking changes at the top.
4. **Publish release**.

### 8. Move to the next development version

```bash
mvn versions:set -DnewVersion=0.1.1-SNAPSHOT -DgenerateBackupPoms=false
git commit -am "chore: start 0.1.1-SNAPSHOT"
git push origin main
```

`-SNAPSHOT` makes it clear that what's on `main` is not a released version.

## Using the published version in another project

GitHub Packages always needs a token to download, even for public packages. On the machine that
builds the consuming project, add the same `<server>` (id `github`, `${env.GITHUB_ACTOR}` /
`${env.GITHUB_TOKEN}`) to `~/.m2/settings.xml` and export both variables. A token with only
`read:packages` is enough there. Then:

```xml
<repositories>
  <repository>
    <id>github</id>
    <url>https://maven.pkg.github.com/mcharolabs/spring-cache</url>
  </repository>
</repositories>

<dependencies>
  <dependency>
    <groupId>com.mcharolabs</groupId>
    <artifactId>spring-cache</artifactId>
    <version>0.1.0</version>
  </dependency>
</dependencies>
```

## Releasing automatically when you push a tag

Instead of running `mvn deploy` locally (step 5), you can let GitHub Actions publish. The repository
already contains [`.github/workflows/release.yml`](.github/workflows/release.yml): whenever a `v*`
tag is pushed it checks that the tag matches the pom version, runs the tests and deploys to
GitHub Packages with the `GITHUB_TOKEN` GitHub provides, so there is no secret to create.

The release steps then become: set version → commit → tag → `git push origin main v0.1.0`.
Skip step 5; the workflow does it. Watch it under the repository's **Actions** tab.

## Workflows in this repository

| Workflow | Runs on | Does |
|---|---|---|
| [`ci.yml`](.github/workflows/ci.yml) | every push to `main` and every pull request | `mvnw verify`, plus a dry run of the Maven Central packaging |
| [`release.yml`](.github/workflows/release.yml) | a pushed `v*` tag | publishes to GitHub Packages |
| [`publish-central.yml`](.github/workflows/publish-central.yml) | a published GitHub release, or by hand | publishes to Maven Central, see [PUBLISH_MAVEN_CENTRAL.md](PUBLISH_MAVEN_CENTRAL.md) |

## Fixing 401 Unauthorized

`401` always means GitHub did not accept the credentials Maven sent. Check these in order:

| # | Check | How |
|---|---|---|
| 1 | Both variables are set in the terminal running Maven | `echo "$GITHUB_ACTOR"` prints your username and `echo "${GITHUB_TOKEN:0:4}"` prints `ghp_`. If empty: `source ~/.zshrc`, or restart IntelliJ. `export` only lasts for that terminal unless it's in `~/.zshrc`. |
| 2 | It's a **classic** token, not fine-grained | Starts with `ghp_`, not `github_pat_`. Create a classic one (setup step 1). |
| 3 | It has `write:packages` | The `curl ... x-oauth-scopes` check in setup step 3 lists it. |
| 4 | It hasn't expired or been revoked | Same `curl` check returns `HTTP/2 200`, not `401`. |
| 5 | The server id in `settings.xml` is exactly `github` | Same as `<id>github</id>` in `pom.xml`'s `distributionManagement`. Ids are case-sensitive. |
| 6 | Maven reads the `settings.xml` you edited | It must be `~/.m2/settings.xml`. IntelliJ: **Settings → Build Tools → Maven → User settings file** should point to it. |
| 7 | The token is authorized for the organization | If `McharoLabs` uses SSO: token list → **Configure SSO → Authorize**. |
| 8 | Your account can write to the repository | You're an owner/maintainer of `McharoLabs/spring-cache`, or have write access. |

## Troubleshooting

| Error | Cause and fix |
|---|---|
| `401 Unauthorized` on deploy | See [Fixing 401 Unauthorized](#fixing-401-unauthorized). |
| `409 Conflict` on deploy | That version is already published. Bump the version. |
| `422 Unprocessable Entity` | The repository URL in `distributionManagement` doesn't match an existing repository you can write to. |
| Tests fail only on deploy | Same tests as `verify`. Run `mvn clean verify` and fix them first. Never use `-DskipTests` for a release. |
