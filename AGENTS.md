# YoiChat

- Use JDK 25 and the Gradle Wrapper. See [README.md](README.md) for build and run instructions.
- Keep shared code in `common` and loader entry points in `fabric` and `neoforge`.
- After changing shared code, build both mod jars. Check startup on each affected loader.
