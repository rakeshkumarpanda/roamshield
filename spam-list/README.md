# RoamShield spam list

The app downloads `v1/list.json` from the `main` branch whenever the phone is online (at most every 12 hours, or when you tap Update now in the app). Calls from numbers in the list are blocked offline after that.

## Add a number

Add an entry to `entries` and commit to `main`:

```json
{ "type": "EXACT", "value": "+919876500000", "category": "SCAM", "label": "Fake KYC call" }
```

| Field | Values |
| --- | --- |
| `type` | `EXACT` for one number, `PREFIX` for every number that starts with the value |
| `value` | Full international form with `+`, no spaces, for example `+911401` |
| `category` | `TELEMARKETING`, `SCAM`, `LOAN`, `ROBOCALL` or `OTHER` |
| `label` | Short text shown in the app, for example "Fake courier call" |

Only add numbers you have good reason to believe are spam. Do not add numbers of private people. The build checks that this file is valid.
