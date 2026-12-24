# XpiderMetal

## Version

Raise the version before every build, in `defaultConfig` of `app/build.gradle.kts`:

- `versionCode`: add 1.
- `versionName`: add 1 to the last number (`0.4.0` → `0.4.1`). Change the first two only when the user asks.

Every Gradle run that compiles the app counts as a build (`assemble…`, `bundle…`, `install…`, tests), also one
that is repeated after fixing an error. One run with several tasks is a single build, so it raises the version once.

This does it:

```bash
perl -i -pe 's/(versionCode = )(\d+)/$1.($2+1)/e; s/(versionName = "\d+\.\d+\.)(\d+)/$1.($2+1)/e' app/build.gradle.kts
```
