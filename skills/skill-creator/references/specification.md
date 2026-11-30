# Agent Skills format: quick reference

Source: https://agentskills.io/specification. yama validates leniently: a rule break is a warning shown by
`/skills`, and the skill still loads. Only a missing `description` or unparsable frontmatter skips a skill.

## Layout

```
<name>/
├── SKILL.md       required: YAML frontmatter + markdown body
├── references/    optional: extra docs, read on demand
├── assets/        optional: templates, images, data files
└── scripts/       optional: executable code (yama reads it, cannot run it)
```

## Frontmatter fields

| field           | required | rules                                                                                                  |
|-----------------|----------|--------------------------------------------------------------------------------------------------------|
| `name`          | yes      | 1-64 chars, lowercase `a-z`, `0-9`, single hyphens, no leading/trailing hyphen; equals the folder name |
| `description`   | yes      | 1-1024 chars; what the skill does and when to use it                                                   |
| `license`       | no       | license name or a bundled license file                                                                 |
| `compatibility` | no       | ≤ 500 chars; environment needs (tools, network, products)                                              |
| `metadata`      | no       | map of string keys to string values (author, version, ...)                                             |
| `allowed-tools` | no       | experimental, space-separated pre-approved tools; yama parses it but does not enforce it               |

Quote values that contain a colon or start with a special character (`description: "Fix: ..."`).

## Body

Free-form markdown. Recommended: under 500 lines / ~5000 tokens. Put the rest in `references/` and link the files
by relative path, one level deep (`references/forms.md`, not `references/a/b/c.md`).

## How yama loads a skill

1. Discovery at startup, in this order (first one wins on a name collision):
   project skills - `<project>/.yama/skills`, `<project>/.agents/skills`, `skills.paths` from the config and
   `--skills-path`, loaded only with `skills.trustProject = true` - then user skills - `<config-dir>/skills`,
   `~/.agents/skills` - then the skills built into yama.
2. Catalog: every skill's name and description go into the system prompt.
3. `activate_skill(name)` returns the body of `SKILL.md`.
4. `read_skill_resource(name, path)` returns a file from the skill's folder (max 256 KB, no paths outside the folder).
