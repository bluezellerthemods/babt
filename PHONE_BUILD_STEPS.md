# Build BABT from your phone (free, no PC)

## 1. GitHub account
Open https://github.com and sign up / log in (Safari is fine).

## 2. New repository
- Tap **+** → **New repository**
- Name: `babt` (any name is fine)
- Public
- **Do not** add README if you will upload files next (or it is OK either way)
- Create

## 3. Upload these files
On the empty repo page:
- **Add file** → **Upload files**
- Upload **everything inside** the `babt-github-repo` folder from the zip
  (build.gradle, settings.gradle, src, .github, etc.)
- Commit

## 4. Wait for the build
- Open the **Actions** tab
- Open the running **Build BABT** workflow
- Wait until it is green (first run can take a few minutes)

## 5. Download the JAR
- Open the finished workflow run
- Under **Artifacts**, download **babt-jar**
- Unzip that download — inside is:
  `bluezeller-abt-mc-1.21.11-0.9.10-dev.jar`

## 6. Install
Put the JAR in your Minecraft instance `mods` folder (via your launcher’s file access, Documents, etc.) with Fabric + Fabric API for 1.21.11.

If Actions fails, open the red run → **Build mod** log and share the error text.
