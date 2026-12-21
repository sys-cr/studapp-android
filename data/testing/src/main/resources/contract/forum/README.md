# Forum-Antworten von Stud.IP 6.3

**Deutsch** · [English](#english)

Echte Antworten der JSON:API, mit ausgedachten Kennungen, Namen und Adressen.
`course-discussions.json` enthält den Diskussionstyp, wie ihn
`include=discussion-type` mitliefert.

| Datei | Anfrage |
|---|---|
| `course-discussions.json` | `GET /courses/{id}/forum-discussions?include=discussion-type` |
| `discussion-postings.json` | `GET /forum-discussions/{id}/postings?include=author,reactions` |
| `posting-created.json` | Antwort auf `POST /forum-postings` |
| `reaction-created.json` | Antwort auf `POST /forum-posting-reactions` |

---

## English

Real JSON:API answers, with invented ids, names and addresses.
`course-discussions.json` contains the discussion type as delivered by
`include=discussion-type`.

| File | Request |
|---|---|
| `course-discussions.json` | `GET /courses/{id}/forum-discussions?include=discussion-type` |
| `discussion-postings.json` | `GET /forum-discussions/{id}/postings?include=author,reactions` |
| `posting-created.json` | Answer to `POST /forum-postings` |
| `reaction-created.json` | Answer to `POST /forum-posting-reactions` |
