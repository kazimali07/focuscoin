# Built-in adult site list (SPEC 14.2)

The "Block adult sites" switch uses the list stored gzip-compressed at `app/adult-list/adult_domains.txt.gz`, built once at development time. The Gradle build unpacks it into the app's assets as `adult_domains.txt`. The app has no network permission; the list only changes when this file is rebuilt and a new APK is installed.

## Source

- File: the StevenBlack/hosts alternate hosts file that contains only that project's adult-content extension, with no unified base list. It is one of the folders under `alternates/` in the project.
- Project: https://github.com/StevenBlack/hosts
- Downloaded: 1 Dec 2026 (file header: generated 30 November 2026 16:17:45 UTC, 76,815 unique domains). SHA-256 of the downloaded file: `606ee85ddd09c91b1b5e0916c2d50a310f96f6691e5a9f3fcbc17d9033b2d650`.

## Licence

- The combined file is published under the MIT licence: "Copyright © 2026 Steven Black", https://github.com/StevenBlack/hosts/blob/master/license.txt. MIT permits use, copying, modification and redistribution provided the copyright and permission notice are kept with the copies; this file records it.
- That extension merges these upstream lists (authors and licences as recorded in the project for each source):
  - BigDargon, hostsVN: MIT.
  - Clefspeare13 (project no longer on GitHub): MIT.
  - Sinfonietta, hostfiles (two lists): MIT.
  - brijrajparmar27, host-sources: CC BY 4.0.
  - Tiuxo, hosts: CC BY 4.0.
- CC BY 4.0 permits redistribution and adaptation with attribution. Attribution for all of the above is this file and `THIRD_PARTY_NOTICES.md` at the repository root.

## Result

- 64,304 domains, 1,084,685 bytes unpacked (asset limit 3 MB; at least 10,000 lines required); 318,058 bytes compressed.
- From the 76,815 source entries: 11 rejected because `normalize` (SPEC 12.3) refused them or would change them again; 12,500 removed as duplicates, almost all a `www.` name next to its bare name. The source is well under 150,000 domains, so nothing was trimmed.
- `app/src/main/res/values/adult_list.xml` holds the count (`adult_domain_count`) that the Websites screen shows; `AdultSitesTest.theCountShownOnScreenIsTheAssetsLineCount` keeps the two equal.
- Debug builds add `app/src/debug/assets/adult_domains_debug.txt` with the single test domain `focuscoin-adult-test.example`. The release APK does not contain it.

## Conversion steps

1. Download the hosts file above into an empty folder outside the project (send no identifying headers).
2. From the project root run `python -I tools/build-adult-list.py <path to the downloaded hosts file>`.
3. The script:
   1. reads every non-comment line `<address> <domain>` and keeps `<domain>`; skips `localhost`-style boilerplate;
   2. applies a copy of `Websites.normalize` (trim, lowercase, drop scheme, cut at `/ ? # :` or whitespace, drop a leading `www.`, validate labels and the letters-only last label) and keeps the result only when `normalize` returns it unchanged a second time;
   3. removes duplicates, sorts (plain character order), and writes one domain per line with `\n` endings, no comments and no blank lines, gzip-compressed to `app/adult-list/adult_domains.txt.gz` with fixed settings (highest compression, no file name, modification time 0), so the same list always gives the same bytes;
   4. writes the line count to `adult_list.xml`;
   5. prints counts only, never a domain.
4. Run the unit tests: `AdultSitesTest` unpacks the stored file and checks the format, the size limits, the count and that sample lines match; `AdultListAssetTest` checks that the build put the same bytes into the app's assets.
