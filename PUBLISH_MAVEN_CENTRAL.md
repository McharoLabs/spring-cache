# Publishing to Maven Central (future)

This guide is for when `spring-cache` should be available from Maven Central, the default
repository every Maven and Gradle build already uses. Users then need **no** `<repositories>`
block and **no** GitHub token.

Publishing goes through the **Sonatype Central Portal** (https://central.sonatype.com). The old
OSSRH / `oss.sonatype.org` flow was shut down in 2025, so older tutorials that mention
`nexus-staging-maven-plugin` no longer apply.

> For day-to-day releases to GitHub Packages, see [DEPLOY.md](DEPLOY.md).

Official references:
[Central Portal guide](https://central.sonatype.org/publish/publish-portal-guide/) ·
[Maven plugin guide](https://central.sonatype.org/publish/publish-portal-maven/) ·
[Requirements](https://central.sonatype.org/publish/requirements/)

## What Maven Central requires

| Requirement | Status in this project |
|---|---|
| Verified namespace for the `groupId` | **To do** (see step 2) |
| `name`, `description`, `url` in the pom | Done |
| `licenses` in the pom | **To do**: no license chosen yet |
| `developers` in the pom | **To do** |
| `scm` in the pom | Done |
| `-sources.jar` and `-javadoc.jar` | **To do** (added by the profile below) |
| GPG signature (`.asc`) for every file | **To do** (added by the profile below) |
| No `-SNAPSHOT` in the released version | Follow DEPLOY.md versioning |

## One-time setup

### 1. Create a Central Portal account

Sign up at https://central.sonatype.com. Signing in **with GitHub** is the easiest option.

### 2. Verify the namespace (groupId)

Maven Central must know you own the `groupId`. There are two options:

**Option A: keep `com.mcharolabs`** (needs the domain `mcharolabs.com`)

1. Portal → **Namespaces → Add Namespace** → `com.mcharolabs`.
2. The portal shows a verification key. Add it as a DNS **TXT** record on `mcharolabs.com`.
3. Click **Verify**. DNS can take a while to update.

**Option B: use `io.github.mcharolabs`** (no domain needed)

If you signed in with the GitHub account or organization `McharoLabs`, `io.github.mcharolabs` is
verified for you (or verify it by creating the temporary public repository the portal asks for).
You would then change `<groupId>` to `io.github.mcharolabs`. That breaks the coordinates for
existing users, so do it in a version that already has breaking changes.

### 3. Create a publishing token

Portal → your account → **View Account → Generate User Token**. You get a username and a password
(both random strings, not your login). Add them to `~/.m2/settings.xml`:

```xml
<settings>
  <servers>
    <server>
      <id>central</id>
      <username>${env.CENTRAL_TOKEN_USERNAME}</username>
      <password>${env.CENTRAL_TOKEN_PASSWORD}</password>
    </server>
  </servers>
</settings>
```

```bash
# ~/.zshrc
export CENTRAL_TOKEN_USERNAME=xxxxxxxx
export CENTRAL_TOKEN_PASSWORD=xxxxxxxxxxxxxxxx
```

### 4. Create a GPG key and publish it

Every file must be signed, and Maven Central checks the signature against public key servers.

```bash
brew install gnupg pinentry-mac
gpg --full-generate-key                 # choose ECC (or RSA 4096), your name and email, a strong passphrase
gpg --list-secret-keys --keyid-format=long
# sec   ed25519/ABCDEF1234567890 ...    <- ABCDEF1234567890 is your key id

gpg --keyserver keys.openpgp.org --send-keys ABCDEF1234567890
gpg --keyserver keyserver.ubuntu.com --send-keys ABCDEF1234567890
```

For `keys.openpgp.org`, confirm the email it sends you, otherwise the key has no identity attached.

Keep a backup of the private key somewhere safe (`gpg --export-secret-keys --armor KEYID > private.asc`)
and **never commit it**.

### 5. Complete the pom

Pick a license first (Apache-2.0 is the usual choice for Spring libraries) and add a `LICENSE`
file to the repository. Then add to `pom.xml`, next to `<scm>`:

```xml
<licenses>
  <license>
    <name>Apache License, Version 2.0</name>
    <url>https://www.apache.org/licenses/LICENSE-2.0.txt</url>
    <distribution>repo</distribution>
  </license>
</licenses>

<developers>
  <developer>
    <id>godfrey.steven</id>
    <name>Godfrey Steven</name>
    <organization>McharoLabs</organization>
    <organizationUrl>https://github.com/McharoLabs</organizationUrl>
  </developer>
</developers>
```

Then add a `central` profile inside `<profiles>`. Keeping it in a profile means normal builds and
GitHub Packages deploys are not affected:

```xml
<profile>
  <id>central</id>
  <build>
    <plugins>
      <!-- -sources.jar -->
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-source-plugin</artifactId>
        <executions>
          <execution>
            <id>attach-sources</id>
            <goals><goal>jar-no-fork</goal></goals>
          </execution>
        </executions>
      </plugin>

      <!-- -javadoc.jar -->
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-javadoc-plugin</artifactId>
        <configuration>
          <doclint>none</doclint>  <!-- Lombok-generated code has no javadoc -->
        </configuration>
        <executions>
          <execution>
            <id>attach-javadocs</id>
            <goals><goal>jar</goal></goals>
          </execution>
        </executions>
      </plugin>

      <!-- .asc signatures -->
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-gpg-plugin</artifactId>
        <version>3.2.8</version>
        <executions>
          <execution>
            <id>sign-artifacts</id>
            <phase>verify</phase>
            <goals><goal>sign</goal></goals>
          </execution>
        </executions>
      </plugin>

      <!-- upload to the Central Portal -->
      <plugin>
        <groupId>org.sonatype.central</groupId>
        <artifactId>central-publishing-maven-plugin</artifactId>
        <version>0.12.0</version>
        <extensions>true</extensions>
        <configuration>
          <publishingServerId>central</publishingServerId>   <!-- matches settings.xml -->
          <autoPublish>false</autoPublish>                   <!-- review in the portal first -->
          <waitUntil>validated</waitUntil>
        </configuration>
      </plugin>
    </plugins>
  </build>
</profile>
```

The source and javadoc plugin versions come from the Spring Boot parent. Check
https://central.sonatype.com for newer versions of the other two before you start.

Because `central-publishing-maven-plugin` uses `<extensions>true</extensions>`, `mvn deploy -Pcentral`
uploads to Maven Central **instead of** GitHub Packages. Run `mvn deploy` without the profile when
you want GitHub Packages.

## Publishing a release

Do steps 1 to 4 of [DEPLOY.md](DEPLOY.md) first (clean `main`, set version, test, commit and tag).
Then:

### 1. Dry run locally

```bash
mvn clean verify -Pcentral
ls target/*.jar target/*.asc
```

You should see the main, `-sources` and `-javadoc` jars, each with a `.asc` file next to it.
GPG asks for your passphrase the first time.

### 2. Upload

```bash
mvn clean deploy -Pcentral
```

The plugin bundles everything, uploads it and waits until the portal has validated it.

### 3. Review and publish

1. Open https://central.sonatype.com/publishing/deployments.
2. The deployment should be **VALIDATED**. If it shows **FAILED**, the page lists what's missing
   (usually a signature, javadoc jar or pom field). Drop it, fix it, and deploy again with the same version.
3. Click **Publish**.

It usually appears at https://central.sonatype.com/artifact/com.mcharolabs/spring-cache within
30 minutes, and in search and `repo1.maven.org` a bit later.

**A version published to Maven Central can never be changed or deleted.** That's why
`autoPublish` is `false` above. Once you trust the process, you can set it to `true`.

### 4. Finish the release

Continue with steps 6 to 8 of [DEPLOY.md](DEPLOY.md) (push, GitHub release, next SNAPSHOT).

### 5. Update the README

Remove the GitHub Packages `<repositories>` block and token instructions from the README
installation section. With Maven Central, the dependency alone is enough:

```xml
<dependency>
  <groupId>com.mcharolabs</groupId>
  <artifactId>spring-cache</artifactId>
  <version>0.2.0</version>
</dependency>
```

## Optional: publish from GitHub Actions

Add these repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | Value |
|---|---|
| `CENTRAL_TOKEN_USERNAME` | user token username from step 3 |
| `CENTRAL_TOKEN_PASSWORD` | user token password from step 3 |
| `GPG_PRIVATE_KEY` | output of `gpg --export-secret-keys --armor KEYID` |
| `GPG_PASSPHRASE` | your GPG passphrase |

```yaml
name: Publish to Maven Central

on:
  release:
    types: [published]

jobs:
  publish:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "26"
          cache: maven
          server-id: central
          server-username: CENTRAL_TOKEN_USERNAME
          server-password: CENTRAL_TOKEN_PASSWORD
          gpg-private-key: ${{ secrets.GPG_PRIVATE_KEY }}
          gpg-passphrase: MAVEN_GPG_PASSPHRASE
      - run: mvn -B clean deploy -Pcentral
        env:
          CENTRAL_TOKEN_USERNAME: ${{ secrets.CENTRAL_TOKEN_USERNAME }}
          CENTRAL_TOKEN_PASSWORD: ${{ secrets.CENTRAL_TOKEN_PASSWORD }}
          MAVEN_GPG_PASSPHRASE: ${{ secrets.GPG_PASSPHRASE }}
```

## Troubleshooting

| Problem | Fix |
|---|---|
| `401` on upload | Use the **user token** from the portal, not your login password. Server id must be `central`. |
| "Namespace not verified" | Finish step 2. The `groupId` must exactly match, or be under, a verified namespace. |
| "Invalid signature" / "key not found" | Public key not on a key server yet, or the email on keys.openpgp.org not confirmed. |
| "Missing javadoc" / "missing sources" | You deployed without `-Pcentral`. |
| "Project license / developers missing" | Finish step 5. |
| `gpg: signing failed: Inappropriate ioctl for device` | Run `export GPG_TTY=$(tty)` and try again. |
