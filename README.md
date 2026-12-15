# SafePath UNIMAS — Member A (`feature/member-a-contacts`)

This branch contains **only Member A's implementation** (Trusted Contacts, Room local database, input validation, and shared navigation bar) so Member A can present and demonstrate their own code cleanly without other members' screens.

The full integrated 5-screen team app lives on the `main` branch.

## Member A Files

| File | Purpose |
|---|---|
| `app/src/main/java/com/apexapps/safepath/TrustedContactsActivity.kt` | Trusted Contacts screen: add, list, edit, delete contacts with validation & delete confirmation dialog |
| `app/src/main/java/com/apexapps/safepath/TrustedContactStore.kt` | Room `@Entity` (`TrustedContact`), `@Dao` (`TrustedContactDao` with `observeAll`, `findByPhone`, `insert`, `update`, `delete`), and `AppDatabase` singleton |
| `app/src/main/java/com/apexapps/safepath/ContactValidator.kt` | Nickname & Malaysian mobile number validation, normalization (`+60` → `01XXXXXXXX`), and display formatting (`012-345 6789`) |
| `app/src/main/java/com/apexapps/safepath/SafePathActivity.kt` | Shared base Activity, light/dark palette, and bottom navigation bar controller |
| `app/src/main/res/layout/view_bottom_navigation.xml` | Shared four-tab bottom navigation bar layout |

## Demo & Test Checklist (A1–A11)

- **A1:** Add `Kak Ain` / `012-345 6789` → shown as `012-345 6789`, toast `"Contact saved on this phone."`
- **A2:** Add `+60 11-2345 6789` → saved as `01123456789`, shown as `011-2345 6789`
- **A3:** Empty nickname → red error `"Enter a nickname."`
- **A4:** Short number `0123` → red error `"Enter a Malaysian mobile number, such as 012-345 6789."`
- **A5:** Non-digits `012-abc-4567` → red error `"Use digits only, such as 012-345 6789."`
- **A6:** Duplicate phone number → red error `"This number is already saved as <name>."`
- **A7:** Tap Edit, update nickname, tap `Update contact` → toast `"Contact updated."`
- **A8:** Tap Delete → Cancel (kept), then Delete → Delete (removed, toast `"Contact deleted."`)
- **A9:** Restart app from Recents → contacts persist in Room (`safepath.db`)
- **A10:** Airplane mode → works fully offline
- **A11:** Dark mode → switches cleanly to dark theme
