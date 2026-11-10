#!/usr/bin/env python3
"""Run from an assigned team's existing shell; write only within that cwd.

Source is read-only. Do not copy application tooling, secrets or Git state.
No network, package installation, model calls, agents or services are started.
"""
import hashlib
import json
from pathlib import Path
import re
import shutil

SOURCE = Path('/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android')
ROOTS = {name: Path('/Users/woojin/orca/workspaces/dasi-siheung-android') / name
         for name in ('common', 'provider')}
ROOTS['test'] = SOURCE
root = Path.cwd().resolve()
team = next((name for name, path in ROOTS.items() if path == root), None)
if team is None:
    raise SystemExit('Refusing: cwd is not an assigned Android worktree')


def destination(relative):
    path = root / relative
    for parent in (path, *path.parents):
        if parent == root:
            break
        if parent.is_symlink():
            raise RuntimeError(f'Refusing existing symlink: {relative}')
    if not path.resolve().is_relative_to(root):
        raise RuntimeError('Destination escapes assigned worktree')
    return path


lock = json.loads((SOURCE / 'docs/orchestration/skills-lock.json').read_text())
assert len(lock['skills']) == 13
records = []
# Validate the entire input and destination set before any copying.
for skill in lock['skills']:
    name = skill['name']
    assert re.fullmatch(r'[a-z0-9-]+', name)
    source = SOURCE / skill['installedPath']
    target = destination(skill['installedPath'])
    for file in source.rglob('*'):
        assert not file.is_symlink(), file
        if file.is_file():
            assert file.suffix in ('.md', '.txt', '.yaml', '.yml', '.json', ''), file
            assert not re.search('[\uac00-\ud7a3]', file.read_text()), file
            existing = destination(str(target.relative_to(root) / file.relative_to(source)))
            if existing.exists():
                assert existing.read_bytes() == file.read_bytes(), existing
    for file in skill['files'] + skill.get('localFiles', []):
        assert hashlib.sha256((source / file['path']).read_bytes()).hexdigest() == file['sha256']
    alias = root / skill['codexAlias']
    destination(str(alias.parent.relative_to(root)))
    if alias.exists() or alias.is_symlink():
        assert alias.is_symlink() and alias.resolve() == target.resolve(), alias
    records.append((skill, source, target, alias))

report = destination('docs/orchestration/shared-skills.md')
receipt = destination('docs/orchestration/skills-installation.json')
entrypoints = [destination(name) for name in ('AGENTS.md', 'CLAUDE.md', 'ANTIGRAVITY.md')]
for skill, source, target, alias in records:
    if source.resolve() != target.resolve():
        shutil.copytree(source, target, dirs_exist_ok=True)
    alias.parent.mkdir(parents=True, exist_ok=True)
    if not alias.is_symlink():
        alias.symlink_to(Path('../../.claude/skills') / skill['name'], target_is_directory=True)
    assert alias.resolve() == target.resolve()

report.parent.mkdir(parents=True, exist_ok=True)
report.write_text('''# Shared Android Development Skills

Owner: the assigned worktree team. Authorized by the user on 2026-10-23.
All 13 canonical skills are installed locally in .claude/skills; .agents/skills
contains aliases to those same local files. Instructions and metadata are English.
Read the canonical test-worktree docs/orchestration/skills.md for application
constraints. Its source commits and hashes are in skills-lock.json there.

Use only skills relevant to assigned common/provider/test tasks. writing-plans,
grill-me and grilling remain opt-in. Existing team/file ownership takes precedence.
Do not create sessions, branches, commits, pushes or dependencies automatically.
Write and run development commands only inside this assigned Android worktree.
Other worktrees and backend/web/infra/docs are read-only: no mutations, Git changes,
builds, tests, installation, generators or services there. Do not change parent
directories or global settings. Never use symlinks/scripts to write outside the
allowed root. Figma/Notion are read-only; no editing, comments or state changes.
Do not edit the user feature, push directly to main/test, auto-merge or delete
branches arbitrarily. Forward these boundaries to every authorized worker.

PentAGI remains a single test-worktree deployment, not a branch skill. Never copy
tools/pentagi, API keys, .env, administrator credentials or Docker state here.
This installation did not change Git branches, application code or build settings.
Runtime auto-discovery in an already-open agent is unverified. Name the skill
explicitly on the next turn or verify it in the next normally started session.
''')
section = '''
<!-- shared-android-skills:start -->
## Shared development skills

Read `docs/orchestration/shared-skills.md` before selecting project skills.
Thirteen English skills are available in `.claude/skills/` and `.agents/skills/`.
Preserve current worktree/file ownership and opt-in planning/interview policies.
PentAGI is maintained only in the test deployment; do not duplicate it or secrets.
<!-- shared-android-skills:end -->
'''
for entry in entrypoints:
    original = entry.read_text() if entry.exists() else ''
    if '<!-- shared-android-skills:start -->' not in original:
        entry.write_text(original.rstrip() + '\n' + section)
receipt.write_text(json.dumps({
    'team': team, 'writeRoot': str(root), 'owner': f'{team} setup terminal',
    'sourceRoot': str(SOURCE), 'skills': [s['name'] for s, *_ in records],
    'count': len(records), 'status': 'installed-and-file-verified',
    'sourceLockSha256': hashlib.sha256((SOURCE / 'docs/orchestration/skills-lock.json').read_bytes()).hexdigest(),
    'secretsCopied': False, 'pentagiDuplicated': False,
    'agentRuntimeDiscovery': 'not verified',
}, indent=2) + '\n')
print(f'TEAM_SKILLS_READY {team}: {len(records)} skills; local aliases; no secrets copied')
