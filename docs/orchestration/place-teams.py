import json, subprocess
from pathlib import Path
root=Path(__file__).resolve().parents[2]
manifest=root/'docs/orchestration/teams.json'
data=json.loads(manifest.read_text())
for team in data['teams']:
    for member in team['members']:
        if member['status']!='pending_launch': continue
        prompt=f"""당신은 다시시흥 Android 오케스트라 {team['name']}의 {member['role']} 담당입니다. 배정 경로: {team['path']}, 실제 브랜치: {team['branch']}. 이 경로에서 AGENTS.md, 모델별 CLAUDE.md 또는 ANTIGRAVITY.md, docs/orchestration/README.md를 먼저 읽으세요. 총괄 명부는 {manifest} 입니다. 쓰기·개발 명령은 자신의 Android worktree 내부만 허용합니다. 다른 팀 Android worktree는 읽기만 허용합니다. {data['referenceRoot']} 아래 backend/web/infra/docs 저장소는 읽기 전용 참고용이며 수정·생성·삭제·Git 변경·빌드·설치·서비스 실행을 절대 하지 마세요. 상위 폴더·전역 설정 변경도 금지합니다. Figma와 Notion은 읽기 전용이며 편집·댓글·상태 변경 금지입니다. 하위 작업자에게 같은 제한을 전달하세요. 같은 파일 동시 편집 금지. user 영역은 다른 개발자 담당입니다. 현재는 팀 배치와 역할 인지만 수행합니다. 앱 구현·파일 수정·브랜치 변경·추가 에이전트 생성 없이 역할과 경계를 짧게 확인하고 대기하세요. 이후 보고서를 배정받으면 Android docs/orchestration/reports/{team['id']}/{member['agent']}.md만 씁니다. 검수·연동 증거가 없으면 미확인으로 표시하세요."""
        if team['id']=='figma':
            prompt+=f" Figma 참고 링크: {data['figmaUrl']}. Figma 도구 호출 전 해당 Figma 스킬을 반드시 읽으세요. 지금은 링크를 전달받은 상태이며 실제 디자인·코드 확인 작업은 후속 지시를 기다리세요."
        if team['id']=='notion':
            prompt+=' Notion 페이지 링크는 아직 확인되지 않았습니다. 실제 접근과 기획 확인이 완료되었다고 주장하지 말고 후속 페이지 지정 또는 연결 검색 지시를 기다리세요.'
        cmd=['orca','agent','launch','--agent',member['agent'],'--worktree','path:'+team['path'],'--prompt',prompt,'--json']
        result=subprocess.run(cmd,cwd=team['path'],capture_output=True,text=True)
        receipt=root/'docs/orchestration'/('launch-'+team['id']+'-'+member['agent']+'.json')
        receipt.write_text(result.stdout if result.stdout else json.dumps({'stderr':result.stderr,'exitCode':result.returncode}))
        try:
            payload=json.loads(result.stdout)
            outcome=payload['result']['outcome']
            member.update(terminal=outcome['handle'],status='launched_prompt_delivered',surface=outcome['kind'])
            subprocess.run(['orca','terminal','rename','--terminal',outcome['handle'],'--title',team['id']+' · '+member['agent']+' · '+member['role'],'--json'],capture_output=True,text=True)
            print(team['id'],member['agent'],outcome['handle'],'prompt delivered',flush=True)
        except Exception:
            member.update(status='launch_needs_inspection',receipt=str(receipt))
            print(team['id'],member['agent'],'launch needs inspection',flush=True)
        manifest.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
        if member['status']=='launch_needs_inspection': break
    if any(m['status']=='launch_needs_inspection' for m in team['members']): break
