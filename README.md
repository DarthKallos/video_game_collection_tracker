# Cartfolio: a video game collection tracker for Android

Search a title, scan a barcode or photograph the box, and Cartfolio fills in the details and cover. It's built the
same way as Figfolio, the figure tracker, and Shelfie, the book tracker.

## Features
- **Built-in game list** of about 77,000 releases on 43 consoles and handhelds, from the Atari 2600 to the Nintendo Switch.
  Searching it works offline and has no limit. About 70% of them have a cover, which is loaded from the internet.
- **Add by name:** `zelda n64`, `final fantasy 7 ps1`, or the product code on the disc or cartridge (`SLUS-20915`).
  Your own region is listed first.
- **Add by barcode.** About 9,800 PlayStation and PlayStation 2 releases are recognized offline. Others are looked up in
  UPCitemdb, and then filled in from the built-in list when it has the same game.
- **Add by photo** of a box, cartridge or disc. The text is read on the phone and compared with the known titles.
- **Search online too** for newer games (PlayStation 4 and 5, Xbox One and Series), consoles and controllers.
- **Add from a web page.** Share a shop or database page from your browser to Cartfolio, or paste its link.
- **Add several at once.** Tick results in the list, then add them all as Owned, Wanted or another status.
- **Three views:** list, gallery, and a shelf with the covers facing out.
- **Sort** by name, platform, series, publisher, release year or your own order, and **filter** by platform and status.
- **Your copy:** complete, loose, box without manual, or sealed; whether you've played it; quantity, price paid,
  current value and notes. The top bar adds up what your games are worth.
- **Export** a CSV or share a list as text. **Import** the CSV to restore it or move to another phone.
  Photos you took yourself are not in the CSV.
- Everything is stored on the phone in a Room (SQLite) database. You don't need an account.

## Running it
1. Install **Android Studio** (Ladybug 2024.2 or newer).
2. **File → Open** and select this folder. Let Gradle sync.
3. Plug in a phone with USB debugging on, or start an emulator, then press **Run ▶**.

Requires Android 8.0 (API 26) or newer with Google Play services. The photo reader is downloaded through
Play services when the app is installed, so the first scan may need a minute and an internet connection.

## Project layout
```
app/src/main/java/com/example/cartfolio/
├── MainActivity.kt           navigation, and pages shared from other apps
├── data/                     Room database, photos, CSV export and import
├── lookup/
│   ├── GameLookup.kt         decides where to look
│   ├── GameCatalog.kt        searches the built-in list
│   ├── Platforms.kt          console names and their other spellings
│   ├── ProductSearch.kt      UPCitemdb: remembers answers and waits out limits
│   ├── TitleParser.kt        name, platform and edition from a shop title
│   ├── PageReader.kt         details from a web page
│   └── BoxScanner.kt         ML Kit: barcode + text recognition
└── ui/                       screens; ShelfView.kt is the shelf
tools/build_catalog.py        makes the built-in list
```

## The game list
`app/src/main/assets/games.tsv` is made from the [libretro database](https://github.com/libretro/libretro-database)
(CC BY-SA 4.0), which gathers No-Intro, Redump, GameTDB, PSX Data Center and others. The covers stay in the
[libretro-thumbnails](https://github.com/libretro-thumbnails/libretro-thumbnails) project and belong to their publishers.
To update the list, run `python3 tools/build_catalog.py /tmp/catalog` with Git installed.

- There are no PlayStation 4, PlayStation 5, Xbox One or Xbox Series games in it.
- Switch games have no covers there, and PlayStation 3 and Xbox 360 games almost none.
- Some Switch and PS Vita games in it may only have been sold as downloads.

## UPCitemdb limits
The free service allows about 100 lookups a day, of which 20 can be searches by name, so Cartfolio only searches it when
the built-in list finds nothing or you tap **Search online too**. Answers are remembered for 60 days.

## Publishing updates
The app checks GitHub for a newer release each time it opens. The repository is set as `cartfolio.githubRepo` in
`gradle.properties`. Releases are built by GitHub Actions (`.github/workflows/release.yml`) when `version.txt` changes.

In the repository, go to **Settings → Secrets and variables → Actions** and add `CARTFOLIO_KEYSTORE_BASE64`,
`CARTFOLIO_KEYSTORE_PASSWORD`, `CARTFOLIO_KEY_ALIAS` and `CARTFOLIO_KEY_PASSWORD`. Every release must be signed with
the same key, or Android won't install it over the old one.

For each release, put the new number in `version.txt` and what changed in `release-notes.md`, then push to `main`.
