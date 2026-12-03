# Next steps

Temporary list; delete this file when it's done.

- [ ] **Downloader code.** Register a short code in the Downloader app that points to the latest
  release APK, and add it to the README as a way to install without a computer.
- [ ] **Update from the app.** Check GitHub releases (at most once a day), download the APK,
  check its signing certificate against the release fingerprint, then install it with
  `PackageInstaller`. Updating no longer needs a computer.
- [ ] **Grants from the TV itself.** Where Network debugging is on, connect to the TV's own adb
  (`127.0.0.1:5555`) after the user accepts the "Allow debugging?" prompt, and run the
  commands that need adb with no computer.
- [ ] **Home button service (decide first).** An optional accessibility service that catches Home
  and opens Foyer, for TVs where Foyer can't become Home or `lock` is too risky. It needs more
  permissions and has side effects (volume keys, a short flash of the stock home), so write the
  trade-offs in docs/DESIGN.md before building it.
- [ ] **Undo record on the TV.** Have `foyer.sh` also keep its record in
  `/data/local/tmp/`, so `rollback` works from another computer or if `~/.foyer/` is lost.
  Add the cases to `tools/test/run.sh`.
