---
name: skill-creator
description: Create a new skill, or improve an existing one, in the Agent Skills format (a folder with a SKILL.md). Use whenever the user wants to make a skill, turn a workflow or this conversation into a skill, write or fix a SKILL.md, sharpen a skill's description so it triggers, or add references to a skill - even if they only say "remember how to do this" or "make this reusable".
license: MIT
metadata:
  author: yama
  version: "1.0"
---

# Creating skills

A skill is a folder that teaches an agent one kind of task. The catalog (name + description of every skill) is always
in the system prompt; the body of `SKILL.md` is loaded only when the agent calls `activate_skill`; extra files are read
only when the body points to them (`read_skill_resource`). Write every skill with that progressive disclosure in mind.

The loop is: **capture intent → write a draft → try it on real prompts → improve → repeat** until the user is happy.
Figure out where the user is in that loop and join there. If they already have a draft, go straight to testing it.

## 1. Capture intent

If the conversation already contains the workflow ("turn this into a skill"), take the steps, corrections and
output formats from it first, and only ask about the gaps. Otherwise ask, a few questions at a time:

1. What should the skill let the agent do?
2. When should it trigger? Which phrases or situations would a user bring?
3. What does a good result look like (format, file, length, tone)?
4. What goes wrong today without the skill? Those mistakes are what the skill must prevent.
5. Two or three realistic prompts to test it with later.

Don't write anything until you can say in one sentence what the skill does and when it is used.

## 2. Choose a name and a location

- `name`: lowercase `a-z`, `0-9` and single hyphens, at most 64 characters, and **the same as the folder name**.
  Prefer a verb or a domain: `release-notes`, `csv-cleanup`, `pdf-forms`.
- Where it goes (yama discovers skills only at startup, so the user must restart yama to pick a new one up):
  - **user skill (the default)**: `<name>/SKILL.md` in the user skills mount (see USER SKILLS in your instructions;
    usually `skills/`, host directory `~/.yama/skills`). Write it there with `fs_write`. It is available in every
    workspace.
  - project skill, only when the user asks for one tied to this project: `.yama/skills/<name>/SKILL.md` under the
    workspace mount. It loads only when the config has `"skills": { "trustProject": true }`.
- If a skill with that name already exists, a project skill shadows a user one and a user skill shadows a built-in
  one. Say so when the user picks a taken name.

## 3. Write SKILL.md

```markdown
---
name: <name>
description: <what it does>. Use whenever <situations and phrases>, even if <the less obvious cases>.
license: MIT              # optional
metadata:                # optional, string values
  version: "1.0"
---

# <Title>

<instructions>
```

### The description is the trigger

The agent sees only the descriptions when it decides which skill to activate, so all "when to use" information
belongs there, not in the body. Rules:

- Say what the skill does **and** when to use it, with the words a user would actually type.
- Be a little pushy: agents tend to under-trigger. "Use whenever the user mentions dashboards, metrics or
  charts, even if they don't say 'dashboard'" beats "Builds dashboards".
- Name near misses it should **not** handle when another skill or the plain agent does them better.
- At most 1024 characters. One paragraph, no line breaks.

### The body

- Keep it under ~500 lines. If it grows past that, move detail into `references/` and say in the body when to read
  each file ("For the full field list, read `references/fields.md`").
- Write in the imperative: "Write the file to …", "Ask before …".
- **Explain why**, not only what. The agent is smart; a reason lets it handle the cases you didn't foresee. If you
  catch yourself writing ALWAYS or NEVER in capitals, that's a sign to explain the reason instead.
- Show the output format with a template or a short example; one good example teaches more than a paragraph.
- Be general. Don't overfit to the test prompts: the skill will be used on prompts you have never seen.
- Remember the agent's real tools. In yama there is no shell: a skill can ship `scripts/`, but the agent can only
  read them, not run them. Rely on the tools in the system prompt (files, `wget`, subagents, MCP tools).
- No secrets, API keys or personal data in a skill.

### Optional folders

```
<name>/
├── SKILL.md          required
├── references/       docs read on demand (one topic per file; add a table of contents to long ones)
├── assets/           templates and other files used in the output
└── scripts/          code for agents that have a shell (yama only reads it)
```

The exact format rules are in `references/specification.md`. Read it when you are unsure about a field.

## 4. Test it

1. Ask the user to restart yama and run `/skills`: the new skill must be listed without warnings. A warning means a
   rule above is broken (name/folder mismatch, description too long, bad YAML); a skill with a missing description
   or broken frontmatter is skipped.
2. Run the test prompts from step 1 in a fresh session. Check two things for each:
   - **Triggering**: did the agent call `activate_skill` for it? If not, the description is too narrow or too vague.
   - **Result**: does the output match what the user wanted?
3. Also try one or two prompts that look similar but should **not** trigger the skill.

Show the results to the user and ask for feedback on each one. Empty feedback means it was fine.

## 5. Improve

- Fix the cause, not the one example: if the agent got something wrong, ask which instruction let it happen.
- Remove what isn't pulling its weight. If the agent wastes steps because of an instruction, cut it.
- If every test run rebuilds the same helper or template, put it into `assets/` or `references/` once.
- Bump `metadata.version` when you change a shared skill.
- Repeat steps 4 and 5 until the user is happy or the changes stop helping.

## Checklist before you finish

- [ ] `name` matches the folder, lowercase-hyphen, ≤ 64 chars
- [ ] `description` says what + when, in the user's words, ≤ 1024 chars
- [ ] body is under ~500 lines, imperative, explains why, has an example of the output
- [ ] every file in `references/` or `assets/` is mentioned in the body, with when to read it
- [ ] no secrets, no instructions that need tools the agent doesn't have
- [ ] the user knows where the skill is and that yama must be restarted to load it
