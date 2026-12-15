# Neon City — copy registry (TODO(copy))

Story text is written or approved by the owner, never invented by Claude Code (spec § 13.4). Every key the game needs but has no approved text yet goes here. At runtime a missing line is simply not shown.

Tone: dry, short, facts and numbers; dossier / log / messenger / note formats; no exclamation marks, no rhetorical questions, no pathos (spec § 13). Ukrainian first, English translated from it.

| Key | Where shown | Trigger | Voice | Max chars | Approved example (spec) | uk | en |
|---|---|---|---|---|---|---|---|
| `neon.class.str` … `neon.class.wil`, `neon.class.harmony` | Class step, Dossier "Class" | always | — | 16 | DIS → «Аскет» (§ 2.2, 2.4) | TODO(copy) | TODO(copy) |
| `neon.shadow.*` (8) | Shadow step, Dossier | always | — | 20 | «нічний скрол» (§ 2.4); Static forms «Нескінченна стрічка», «Туман відкладання», «Сірий сон», «Порожній гаманець» (§ 3.3) | interim UI labels in `feature/game` strings: Скрол, Відкладання, Сон, Витрати, Солодке й фастфуд, Алкоголь і куріння, Ігри й серіали, Безлад — owner to confirm | same, en |
| `neon.origin.*.for` (4) | Origin step subtitle | always | — | 60 | «Для кого» column of § 2.3 (used as is) | used | translated |
| `neon.dossier.npc.<district>` | Under the Dossier, 1–2 lines from the home-district NPC | Dossier opened | home NPC | 120 | «Півроку. Подивимось, що з цього вийде. Почни з того, щоб лягати вчасно.» (§ 2.4) | TODO(copy) | TODO(copy) |
| `neon.note.advice.<weakest district>` | Weekly note, the one advice line | weekly note shown | Ф. | 60 | «На цей тиждень: просто записуй витрати.» (§ 2.5, Market) | TODO(copy) for the other 4 districts | TODO(copy) |
| `neon.comeback.npc` | Comeback banner / toast, Warden line | comeback done | Warden | 60 | «Ок. Повернувся. Рахуємо далі.» (§ 7.2) | not shown yet (phase D NpcLine) | TODO(copy) |
| `npc.<stat>.worry` (5) | NPC line | district light < 25 % | district NPC | 90 | none | line hidden | line hidden |
| `npc.<stat>.praise` (5) | NPC line | district light ≥ 70 % | district NPC | 90 | spec 13.3 has examples bound to other triggers (3 workouts a week, 5 notes, a coffee) | line hidden | line hidden |
| `npc.<stat>.comeback` (not relapse) | NPC line | comeback open, trigger not relapse | home district NPC | 90 | only the Warden after a relapse is approved | line hidden | line hidden |
| NPC names (4 of 5) | NPC line speaker | any line | — | 20 | only «Наглядач» (Warden) appears in the spec examples | not shown | not shown |

NPC voices: Riva (Arena, STR) blunt · Oh (Archive, INT) pedantic · Kai (Dojo, DIS) silent · Sola (Market, WLT) ironic · Warden (Tower, WIL) calm.
