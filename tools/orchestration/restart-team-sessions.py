"""Restart the explicitly requested Android roster; preserve setup shells and other repos."""
import json
from pathlib import Path
import subprocess

root = Path.cwd()
assert root == Path('/Users/woojin/orca/projects/Dasi Siheung Org/dasi-siheung-android')
folder = root / 'docs/orchestration/restart-2026-10-23'
folder.mkdir(exist_ok=True)
roster_path = root / 'docs/orchestration/teams.json'
roster = json.loads(roster_path.read_text())
old_lead = 'term_81b734bd-dd63-4b1d-95d2-bb0762fb0398'
old_workers = ['term_425745c2-807a-4706-9f40-d2c213517d7e', 'term_f88a5e1f-b181-4828-aa28-a24ad374e86a', 'term_5a841844-57ca-4347-bbeb-249492d014b7']
boundary = (root / 'AGENTS.md').read_text().split('## 최우선 작업 경계', 1)[1].split('## 역할과 파일 소유권', 1)[0]

def call(args):
    result = subprocess.run(['orca', *args, '--json'], text=True, capture_output=True)
    try:
        value = json.loads(result.stdout)
    except json.JSONDecodeError:
        value = {'ok': False, 'error': result.stderr or result.stdout}
    return value

state = {'owner': 'test GPT/Codex', 'userAuthorizedRestart': True, 'oldCoordinator': old_lead, 'oldWorkers': old_workers, 'newSessions': [], 'errors': []}

def save():
    (folder / 'state.json').write_text(json.dumps(state, ensure_ascii=False, indent=2) + '\n')
    roster_path.write_text(json.dumps(roster, ensure_ascii=False, indent=2) + '\n')

for handle in old_workers:
    read = call(['terminal', 'read', '--terminal', handle, '--limit', '200'])
    (folder / (handle + '-checkpoint.json')).write_text(json.dumps(read, ensure_ascii=False, indent=2) + '\n')
    closed = call(['terminal', 'close', '--terminal', handle])
    (folder / (handle + '-close.json')).write_text(json.dumps(closed, ensure_ascii=False, indent=2) + '\n')
    if not closed.get('ok'):
        state['errors'].append({'stage': 'close', 'terminal': handle, 'receipt': closed})
        save()
        raise SystemExit('Close failed; no duplicate replacement launched')

# Coordinator is last, so it can inherit the complete roster when it starts.
order = [(team, member) for team in roster['teams'] for member in team['members'] if not (team['id'] == 'test' and member['agent'] == 'codex')]
order += [(team, member) for team in roster['teams'] for member in team['members'] if team['id'] == 'test' and member['agent'] == 'codex']
for team, member in order:
    is_lead = team['id'] == 'test' and member['agent'] == 'codex'
    prompt = f'''The user explicitly requested restarting every Android team session after refreshing the backend reference. You are the restarted {team['id']} team {member['agent']} session. Role: {member['role']}. Assigned writable Android worktree: {team['path']}; existing branch: {team['branch']}. Do not create sessions, worktrees or branches. Do not implement or modify files. Read local AGENTS.md, your model-specific entry point, docs/orchestration/shared-skills.md, and the canonical roster {roster_path}. Read the current backend reference guide {root / 'docs/integration/backend-reference.md'} and frontend integration guide {root / 'docs/integration/android-frontend-implementation-guide.md'}. The 13 English project skills are installed; plan/interview skills remain opt-in. Backend snapshot is pinned and read-only. Other repos and Figma/Notion are read-only. PentAGI is a single test deployment on Gemini; do not read/copy secrets or run scans. Only ping is currently confirmed by the source snapshot; mock results are not live integration. Confirm your role, actual model if observable, skill files and boundaries briefly, then idle. Do not claim the prior conversation was resumed: use this roster and checkpoint context instead.

Mandatory unchanged work boundaries:
{boundary}
'''
    if is_lead:
        prompt += f'''\nCoordinator handover: the predecessor is {old_lead}. The restart ledger is {folder / 'state.json'}. You own future coordination after this restart. First finish reading the current roster. Then, as the final restart cleanup requested by the user, run `orca terminal wait --terminal {old_lead} --for tui-idle --timeout-ms 60000 --json`. Read its result; only if it positively proves the predecessor is idle, close exactly that predecessor with `orca terminal close --terminal {old_lead} --json`. Never interrupt or close a working predecessor, any shell or any non-Android terminal. Record the actual cleanup result in a new JSON file under {folder}; do not rewrite state.json while the predecessor may still be finalizing it. Do not launch more sessions, delegate, start implementation or send unsolicited work. After cleanup (or a timeout), report briefly and idle.\n'''
    args = ['agent', 'launch', '--agent', member['agent'], '--worktree', 'path:' + team['path'], '--model', member['assignedModel'], '--effort', member['modelEffort'], '--prompt', prompt]
    reply = call(args)
    (folder / (team['id'] + '-' + member['agent'] + '-launch.json')).write_text(json.dumps(reply, ensure_ascii=False, indent=2) + '\n')
    if not reply.get('ok'):
        state['errors'].append({'stage': 'launch', 'team': team['id'], 'agent': member['agent'], 'receipt': reply})
        save()
        print('FAILED', team['id'], member['agent'], flush=True)
        continue
    result = reply.get('result', {})
    launch = result.get('launch', result)
    handle = launch.get('outcome', {}).get('handle') or result.get('agentTerminalHandle')
    if not handle:
        state['errors'].append({'stage': 'handle', 'team': team['id'], 'agent': member['agent'], 'receipt': reply})
        save()
        print('UNKNOWN HANDLE', team['id'], member['agent'], flush=True)
        continue
    member['previousTerminal'] = member.get('terminal')
    member['terminal'] = handle
    member['status'] = 'restarted'
    member['modelStatus'] = 'requested-at-restart; actual runtime confirmation pending'
    member['restartReceipt'] = str((folder / (team['id'] + '-' + member['agent'] + '-launch.json')).relative_to(root))
    state['newSessions'].append({'team': team['id'], 'agent': member['agent'], 'terminal': handle, 'requestedModel': member['assignedModel'], 'isCoordinator': is_lead, 'launch': launch})
    title = member['sessionTitle']
    rename = call(['terminal', 'rename', '--terminal', handle, '--title', title])
    (folder / (team['id'] + '-' + member['agent'] + '-rename.json')).write_text(json.dumps(rename, ensure_ascii=False, indent=2) + '\n')
    save()
    print('RESTARTED', team['id'], member['agent'], handle, flush=True)
state['status'] = 'all-launched' if len(state['newSessions']) == 15 and not state['errors'] else 'partial'
save()
print('SUMMARY', state['status'], len(state['newSessions']), 'sessions;', len(state['errors']), 'errors', flush=True)
