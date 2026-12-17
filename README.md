# Global Search

**English** · [Русский](docs/readme/ru/README.md)

Find yesterday’s PDF, message a contact or check tomorrow’s calendar from one search field. Global Search brings results down to the keyboard, with the closest match within reach of your thumb.

**[Builds and releases](https://github.com/s1mad/global-search/releases)** · Android 8 and later · [Report a bug](https://github.com/s1mad/global-search/issues/new?template=bug.yml)

| Device search | Unit conversion | Appearance |
|:---:|:---:|:---:|
| <img src="docs/readme/en/assets/search.webp" width="250" alt="Apps above the search field and English keyboard"> | <img src="docs/readme/en/assets/converter.webp" width="250" alt="The query 36 km/h to m/s gives 10 m/s"> | <img src="docs/readme/en/assets/appearance.webp" width="250" alt="Dark appearance settings with palette, icon size and corner controls"> |

## What can I search for?

| Find | Try typing | What you get |
|---|---|---|
| Apps | `yotube` | Find YouTube even with a typo. Search also recognizes transliteration, package names and aliases you give your apps. |
| Settings | `wifi` or `bluetooth` | Jump to the matching Android settings screen. Global Search preferences are searchable too. |
| Contacts | `message Anna` or `call Anna` | Pick a number and open the dialer, SMS or an available messenger. You can also enter a phone number directly. |
| Files | `files: pdf yesterday` | Find PDFs modified yesterday. Combine a name with a file type, extension or date. Enable content search to match text inside supported files. |
| Calendar | `events tomorrow` | See tomorrow’s events from the calendars you choose. Search by event name or date range, then tap an event to open it. |
| Quick actions | `10 min`, `alarm` or `map Berlin` | Start a timer, open your alarms or look up a place in your maps app. |
| Web and apps | `northern lights` | Tap a service to use the same query on DuckDuckGo, YouTube, Wikipedia or another destination. Add your own search URL or choose an app. |

To narrow a query to one source, start it with `apps:`, `settings:`, `contacts:`, `files:`, `calendar:`, `calc:` or `convert:`.

## Calculate in the search field

- **Numbers and equations.** Type `6/8` for a fraction or `x**2 = 9` for both roots. The calculator also handles functions and systems of linear equations.
- **Units and currencies.** Try `36 km/h to m/s` to get **10 m/s**, or `100 USD to EUR` to convert with cached exchange rates. Tap the arrows to swap units. Fiat rates come from the Bank of Russia or the European Central Bank, and crypto rates from Coinbase.
- **Dates.** Type `how many weeks until January 15` for a countdown, or `2024-03-31 - 1 month` to get **February 29, 2024**.

## Make it yours

Long-press an app to give it a name you will remember. Move your favorite sources closer to the search field, hide the others, or switch the grid to left-handed mode. Choose a palette and adjust icon size and corners. You can export your settings and import them on another device.

Searches of your device stay on it. You control access to contacts and calendars and choose where Global Search can look for files. Search terms go to an external search service when you tap it. Currency conversions fetch rate tables and calculate the amount locally.

## Which APK should I install?

For stable updates, choose the [release](https://github.com/s1mad/global-search/releases) marked **Latest**. If you only see a pre-release, a stable build is not yet available.

[Nightly](https://github.com/s1mad/global-search/releases/tag/nightly) is built from new commits on `master` and may have bugs. Its release notes cover changes since the latest stable release. Before the first stable release, they cover the project history. Both channels update the same app. To switch back from Nightly without losing settings, wait for a newer stable build and install its APK.

## Feedback

[Report a bug](https://github.com/s1mad/global-search/issues/new?template=bug.yml) or [request a feature](https://github.com/s1mad/global-search/issues/new?template=feature.yml). For questions and early ideas, join [Discussions](https://github.com/s1mad/global-search/discussions).

[Contributing and pull requests](docs/development/git-workflow.md)

## License

You can run Global Search on personal and company devices. The [Aladdin Free Public License v8](LICENSE) restricts paid distribution by commercial organizations. If you share the app or a modified build, you must also make the corresponding source code available under the same license. Third-party components retain their own licenses.
