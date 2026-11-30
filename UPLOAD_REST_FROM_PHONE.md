# Finish the upload (phone)

The repo has the build system. A few large Java files still need to be added.

## Do this in GitHub (Safari)

1. Open https://github.com/bluezellerthemods/babt
2. Download **BABT-phone-cloud-build.zip** from the chat if you still have it
3. Unzip it on your phone
4. On the repo page: **Add file** → **Upload files**
5. Upload these paths from the zip (keep folders):
   - `src/main/java/com/bluetruefire/aibuilder/AIWorldBuilder.java`
   - `src/main/java/com/bluetruefire/aibuilder/ArchitecturePlanner.java`
   - `src/main/java/com/bluetruefire/aibuilder/BuildProfile.java`
   - `src/main/java/com/bluetruefire/aibuilder/AIPlannerClient.java`
   - Replace `RegionalLayoutPlanner.java` if asked (use the zip version)
6. Commit

## Then build

1. Open the **Actions** tab
2. Wait for **Build BABT** (green)
3. Open the run → **Artifacts** → download **babt-jar**

That JAR is the mod.
