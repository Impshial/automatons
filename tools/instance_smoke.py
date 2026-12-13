"""Launch the user-designated Forge instance for an isolated visual smoke test.
Uses installed game libraries and an offline test identity, never reads launcher credentials.
Restores options.txt and Automatons JARs for a live-instance run. The harness only opens Automatons Lab.
--isolated copies the designated mod set/config into a fresh build folder; it never changes the live instance.
Isolated copies retain their exact reviewed JAR, options and evidence after exit.
"""
from pathlib import Path
import json,re,subprocess,zipfile,shutil,sys,time,hashlib
PROJECT=Path(__file__).resolve().parents[1]
SOURCE_INSTANCE=Path(r'C:\Users\impsh\curseforge\minecraft\Instances\Rackworks Tester')
INSTANCE=SOURCE_INSTANCE
if '--isolated' in sys.argv:
    INSTANCE=PROJECT/'build/packaged-smoke'/time.strftime('%Y%m%d-%H%M%S')
    INSTANCE.mkdir(parents=True,exist_ok=False)
    for folder in ['mods','config','defaultconfigs','resourcepacks']:
        if '--minimal' in sys.argv:
            if folder=='mods':
                mods=INSTANCE/'mods'
                mods.mkdir()
                shutil.copy2(SOURCE_INSTANCE/'mods/guideme-20.1.15.jar',mods)
            continue
        source=SOURCE_INSTANCE/folder
        if source.exists():
            # Review the release pack exactly, without obsolete pages from the installed copy.
            ignore=(lambda directory,names: {'Automatons-Guide'} if Path(directory)==source else set()) if folder=='resourcepacks' else None
            shutil.copytree(source,INSTANCE/folder,ignore=ignore)
    if '--minimal' not in sys.argv and (SOURCE_INSTANCE/'options.txt').exists():shutil.copy2(SOURCE_INSTANCE/'options.txt',INSTANCE/'options.txt')
    print('Isolated game directory:',INSTANCE,flush=True)
    if '--with-jer' in sys.argv:
        shutil.copy2(PROJECT/'build/upstream-current/jer.jar',INSTANCE/'mods/JustEnoughResources-1.20.1-1.4.0.247.jar')
    if '--without-jer' in sys.argv:
        for p in (INSTANCE/'mods').glob('*.jar'):
            if 'justenoughresources' in p.name.lower(): p.unlink()
    if '--without-jade' in sys.argv:
        for p in (INSTANCE/'mods').glob('Jade-*.jar'):
            p.unlink()
INSTALL=Path(r'C:\Users\impsh\curseforge\minecraft\Install')
JAVA=Path(r'C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot\bin\java.exe')
BASE=json.loads((INSTALL/'versions/1.20.1/1.20.1.json').read_text(encoding='utf-8'))
FORGE=json.loads((INSTALL/'versions/forge-47.4.10/forge-47.4.10.json').read_text(encoding='utf-8'))
assert FORGE['mainClass']=='cpw.mods.bootstraplauncher.BootstrapLauncher'
NATIVES=INSTANCE/'smoke-natives' if '--isolated' in sys.argv else PROJECT/'build/smoke-natives'
NATIVES.mkdir(parents=True,exist_ok=True)
def allowed(entry):
    if not entry.get('rules'):return True
    result=False
    for rule in entry['rules']:
        os=rule.get('os') or {}
        if os.get('name','windows')!='windows' or os.get('arch','amd64') not in ['amd64','x86_64']:continue
        if any(bool(v) for v in (rule.get('features') or {}).values()):continue
        result=rule['action']=='allow'
    return result
libs={}
for lib in BASE['libraries']+FORGE['libraries']:
    if not allowed(lib):continue
    parts=lib['name'].split(':');key=parts[0]+':'+parts[1]+(':'+parts[3] if len(parts)>3 else '')
    libs[key]=lib
classpath=[];missing=[]
for lib in libs.values():
    artifact=lib.get('downloads',{}).get('artifact',{})
    if artifact.get('path'):path=INSTALL/'libraries'/artifact['path']
    else:
        group,name,version,*classifier=lib['name'].split(':');path=INSTALL/'libraries'/group.replace('.','/')/name/version/(name+'-'+version+('-'+classifier[0] if classifier else '')+'.jar')
    if not path.exists():missing.append(str(path));continue
    classpath.append(path.as_posix())
    if 'natives-windows' in path.name:
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if name.lower().endswith('.dll'):
                    native=NATIVES/Path(name).name; payload=archive.read(name)
                    if not native.exists() or native.read_bytes()!=payload:native.write_bytes(payload)
if missing:raise SystemExit('Missing installed libraries:\n'+'\n'.join(missing))
classpath.append((INSTALL/'versions/1.20.1/1.20.1.jar').as_posix())
variables={'natives_directory':NATIVES.as_posix(),'launcher_name':'AutomatonsSmoke','launcher_version':'1','classpath':';'.join(classpath),'library_directory':(INSTALL/'libraries').as_posix(),'classpath_separator':';','version_name':'forge-47.4.10','auth_player_name':'AutomatonsTest','game_directory':INSTANCE.as_posix(),'assets_root':(INSTALL/'assets').as_posix(),'assets_index_name':BASE['assetIndex']['id'],'auth_uuid':'f37d81b70e384c42bbebfeac507a9124','auth_access_token':'0','clientid':'0','auth_xuid':'0','user_type':'legacy','version_type':'release'}
if any(a in sys.argv for a in ['--outfit-observer','--elevator-observer','--mourning-audio-observer']):
    variables['auth_player_name']='OutfitObserver'
    variables['auth_uuid']='a8d6d17c60fc44648f3f12acdf35471a'

def expand(value):return re.sub(r'\$\{([^}]+)\}',lambda m:variables[m[1]],value)
def args(entries):
    result=[]
    for entry in entries:
        if isinstance(entry,str):result.append(expand(entry))
        elif allowed(entry):result.extend(expand(v) for v in (entry['value'] if isinstance(entry['value'],list) else [entry['value']]))
    return result
jvm=['-Xmx4G','-Dautomatons.visualSmoke=true']+args(BASE['arguments']['jvm'])+args(FORGE['arguments']['jvm'])
if '--elevator-host' in sys.argv:jvm.extend(['-Dautomatons.quarryElevatorReview=true','-Dautomatons.elevatorHost=true'])
if '--elevator-observer' in sys.argv:jvm.append('-Dautomatons.elevatorObserver='+str(Path(sys.argv[sys.argv.index('--elevator-observer')+1]).resolve()))
if '--outfit-host' in sys.argv:jvm.extend(['-Dautomatons.outfitReview=true','-Dautomatons.outfitHost=true'])
if '--outfit-observer' in sys.argv:jvm.append('-Dautomatons.outfitObserver='+str(Path(sys.argv[sys.argv.index('--outfit-observer')+1]).resolve()))
if '--quarry-lining-review' in sys.argv:
    assert '--isolated' in sys.argv, 'Quarry review requires a disposable instance'
    jvm.append('-Dautomatons.quarryLiningReview=true')
if '--worker-menu-review' in sys.argv:
    assert '--isolated' in sys.argv, 'Worker menu review requires a disposable instance'
    jvm.append('-Dautomatons.workerMenuReview=true')
if '--survival-recovery-review' in sys.argv:
    assert '--isolated' in sys.argv and '--world-copy' in sys.argv, 'Recovery review requires a copied world'
    jvm.append('-Dautomatons.survivalRecoveryReview=true')
if '--settlement-recovery-review' in sys.argv:
    assert '--isolated' in sys.argv and '--world-copy' in sys.argv, 'Settlement review requires a copied world'
    jvm.append('-Dautomatons.settlementRecoveryReview=true')
if '--mourning-audio-review' in sys.argv or '--mourning-audio-observer' in sys.argv:
    assert '--isolated' in sys.argv, 'Mourning audio review requires a disposable instance'
    jvm.append('-Dautomatons.mourningAudioReview=true' if '--mourning-audio-review' in sys.argv else '-Dautomatons.mourningAudioObserver='+str(Path(sys.argv[sys.argv.index('--mourning-audio-observer')+1]).resolve()))
if '--mourning-review' in sys.argv:
    assert '--isolated' in sys.argv, 'Mourning review requires a disposable instance'
    jvm.append('-Dautomatons.mourningReview=true')
if '--infrastructure-review' in sys.argv:
    assert '--isolated' in sys.argv, 'Infrastructure review requires a disposable instance'
    jvm.append('-Dautomatons.infrastructureReview=true')
if '--character-review' in sys.argv:jvm.append('-Dautomatons.characterReview=true')
if '--guard-update-review' in sys.argv:jvm.append('-Dautomatons.guardUpdateReview=true')
if '--character-reload' in sys.argv:jvm.extend(['-Dautomatons.characterReview=true','-Dautomatons.characterReload=true'])
if '--character-network' in sys.argv:jvm.append('-Dautomatons.characterNetwork=true')
if '--outfit-review' in sys.argv:jvm.append('-Dautomatons.outfitReview=true')
if '--outfit-reload' in sys.argv:jvm.extend(['-Dautomatons.outfitReview=true','-Dautomatons.outfitReload=true'])
if '--quick' in sys.argv:jvm.append('-Dautomatons.smokeTicks='+('640' if '--jei-review' in sys.argv else '570'))
if '--jei-review' in sys.argv:jvm.append('-Dautomatons.jeiReview=true')
if '--fall-review' in sys.argv:jvm.append('-Dautomatons.fallReview=true')
if '--infusion-review' in sys.argv:jvm.append('-Dautomatons.infusionReview=true')
if '--mining-review' in sys.argv:jvm.append('-Dautomatons.miningReview=true')
if '--running-review' in sys.argv:jvm.append('-Dautomatons.runningReview=true')
if '--worksite-review' in sys.argv:jvm.append('-Dautomatons.worksiteReview=true')
if '--building-menu-review' in sys.argv:
    assert '--isolated' in sys.argv
    jvm.extend(['-Dautomatons.worksiteReview=true', '-Dautomatons.buildingMenuReview=true'])
if '--lumina-review' in sys.argv:jvm.append('-Dautomatons.luminaReview=true')
if '--current-review' in sys.argv:jvm.append('-Dautomatons.currentReview=true')
if '--luminall-review' in sys.argv:jvm.append('-Dautomatons.luminallReview=true')
if '--machine-review' in sys.argv:jvm.append('-Dautomatons.machineReview=true')
if '--footprints-review' in sys.argv:
    assert '--isolated' in sys.argv
    jvm.extend(['-Dautomatons.ghostReview=true','-Dautomatons.footprintsReview=true'])
if '--ghost-review' in sys.argv:jvm.append('-Dautomatons.ghostReview=true')
if '--pedestal-review' in sys.argv:jvm.extend(['-Dautomatons.ghostReview=true','-Dautomatons.pedestalReview=true'])
if '--housing-review' in sys.argv:jvm.extend(['-Dautomatons.ghostReview=true','-Dautomatons.housingReview=true'])
if '--infusion-update-review' in sys.argv:jvm.append('-Dautomatons.infusionUpdateReview=true')
if '--terrain-review' in sys.argv:
    assert '--isolated' in sys.argv
    jvm.append('-Dautomatons.terrainReview=true')
if '--range-settings-review' in sys.argv:jvm.append('-Dautomatons.rangeSettingsReview=true')
if '--village-review' in sys.argv:
    assert '--isolated' in sys.argv
    jvm.append('-Dautomatons.villageReview=true')
if '--handbook-catalog-review' in sys.argv:jvm.append('-Dautomatons.handbookCatalogReview=true')
if '--quarry-elevator-review' in sys.argv:jvm.append('-Dautomatons.quarryElevatorReview=true')
if '--quarry-burst-review' in sys.argv:jvm.append('-Dautomatons.quarryBurstReview=true')
if '--town-visual-review' in sys.argv:jvm.append('-Dautomatons.townVisualReview=true')
if '--ore-glow-review' in sys.argv:jvm.append('-Dautomatons.oreGlowReview=true')
if '--journeymap-review' in sys.argv:jvm.append('-Dautomatons.journeyMapReview=true')
if '--without-journeymap' in sys.argv:
    assert '--isolated' in sys.argv, 'Remove optional JourneyMap only from an isolated test instance'
    for p in (INSTANCE/'mods').glob('journeymap*.jar'): p.unlink()
jvm=[a+',1.20.1.jar' if a.startswith('-DignoreList=') else a for a in jvm]
game=args(BASE['arguments']['game'])+args(FORGE['arguments']['game'])+['--width','1280','--height','960']
argfile=INSTANCE/'instance-smoke.args'
LOG=INSTANCE/'instance-smoke.log' if '--isolated' in sys.argv else PROJECT/'instance-smoke.log'
argfile.write_text('\n'.join('"'+a.replace('\\','/').replace('"','\\"')+'"' for a in jvm+[FORGE['mainClass']]+game),encoding='utf-8')
if '--inspect' in sys.argv:
    print('Ready: '+str(len(classpath))+' installed libraries, Forge 47.4.10, offline smoke identity.');sys.exit(0)
version=re.search(r'(?m)^mod_version=(.+)$',(PROJECT/'gradle.properties').read_text()).group(1).strip()
jar=PROJECT/'build/libs'/f'automatons-{version}.jar';target=INSTANCE/'mods'/jar.name
assert jar.is_file(), f'Build {version} first'
backup=INSTANCE/'.automatons-test-backups'/time.strftime('%Y%m%d-%H%M%S');backup.mkdir(parents=True)
original_mods=list((INSTANCE/'mods').glob('automatons-*.jar'))
# Finish every backup before changing the selected game directory.
for old in original_mods:
    assert old.resolve().parent==(INSTANCE/'mods').resolve()
    shutil.copy2(old,backup/old.name)
options=INSTANCE/'options.txt';original=options.read_bytes() if options.exists() else None
if original is not None:shutil.copy2(options,backup/'options.txt')
try:
    for old in original_mods:old.unlink()
    shutil.copy2(jar,target)
    if '--isolated' in sys.argv:
        (INSTANCE/'smoke-launch.json').write_text(json.dumps({'version':version,
            'jar_sha256':hashlib.sha256(target.read_bytes()).hexdigest().upper(),
            'options':sys.argv[1:]},indent=2),encoding='utf-8')
    lab=INSTANCE/'saves/Automatons Lab'
    if '--character-reload' in sys.argv:
        assert '--isolated' in sys.argv
        previous=Path(sys.argv[sys.argv.index('--character-reload')+1])
        shutil.copytree(previous/'saves/Automatons Lab',lab)
        shutil.copy2(previous/'character-original.dat',INSTANCE/'character-original.dat')
    elif '--outfit-reload' in sys.argv:
        assert '--isolated' in sys.argv
        previous=Path(sys.argv[sys.argv.index('--outfit-reload')+1])
        shutil.copytree(previous/'saves/Automatons Lab',lab)
        shutil.copy2(previous/'outfit-expectations.json',INSTANCE/'outfit-expectations.json')
    elif '--world-copy' in sys.argv:
        assert '--isolated' in sys.argv, 'Existing-world review requires a disposable instance'
        shutil.copytree(Path(sys.argv[sys.argv.index('--world-copy')+1]),lab,ignore=shutil.ignore_patterns('session.lock'))
    elif not lab.exists():shutil.copytree(PROJECT/'run/saves/Automatons Lab',lab)
    # Review the new default without inheriting the old lab world's display setting.
    lab_config=lab/'serverconfig/automatons-server.toml'
    if '--minimal' in sys.argv:
        assert '--isolated' in sys.argv and '--world-copy' not in sys.argv
        lab_config.unlink(missing_ok=True)
        options.write_text('pauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:5\n', encoding='utf-8')
    if '--guard-update-review' in sys.argv:
        assert '--isolated' in sys.argv, 'Tower review requires a disposable instance'
        # This fixture tests new tower assets, not historical lab configuration migration.
        lab_config.unlink(missing_ok=True)
    if lab_config.exists():
        text=lab_config.read_text(encoding='utf-8')
        lab_config.write_text(re.sub(r'(?m)^(\s*displayHeight\s*=\s*)1\.75\s*$',r'\g<1>1.4',text),encoding='utf-8')
    with LOG.open('w',encoding='utf-8') as log:
        process=subprocess.Popen([str(JAVA),'@'+str(argfile)],cwd=INSTANCE,stdout=log,stderr=subprocess.STDOUT)
        print('Instance client PID',process.pid,flush=True)
        try:
            result=process.wait(timeout=600 if any(a in sys.argv for a in ['--village-review','--worksite-review','--elevator-host','--elevator-observer','--mourning-audio-review','--mourning-audio-observer']) else 360)
        except subprocess.TimeoutExpired:
            # Only terminate the test process started above, never another Minecraft session.
            process.terminate()
            process.wait(timeout=15)
            result=124
            print('Smoke client exceeded its review time limit; see instance-smoke.log.',flush=True)
        if '--footprints-review' in sys.argv and 'TOTEM_FOOTPRINT_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--village-review' in sys.argv and 'VILLAGE_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):result=1
        if '--current-review' in sys.argv and result == 0:
            if not (INSTANCE/'current-review-passed.json').exists() or (INSTANCE/'current-review-failed.txt').exists():
                result=1
                print('Handbook/JER review did not pass; inspect the review marker and runtime log.',flush=True)
        if '--luminall-review' in sys.argv and result == 0:
            log.flush()
            if 'LUMINALL_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
                result=1
                print('Luminall visual review did not complete; inspect the runtime log.',flush=True)
        if any(a in sys.argv for a in ['--outfit-review','--outfit-reload','--outfit-host','--outfit-observer']) and 'OUTFIT_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Outfit review did not complete.',flush=True)
        if any(a in sys.argv for a in ['--character-review','--character-reload']) and 'CHARACTER_DESIGNER_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        print('Instance client exit',result,flush=True)
        if '--guard-update-review' in sys.argv and 'GUARD_UPDATE_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--journeymap-review' in sys.argv:
            expected='JOURNEYMAP_ABSENT_REVIEW_COMPLETE' if '--without-journeymap' in sys.argv else 'JOURNEYMAP_REVIEW_COMPLETE'
            if expected not in LOG.read_text(encoding='utf-8',errors='replace'):
                result=1
                print('JourneyMap review did not complete.',flush=True)
        if '--infusion-update-review' in sys.argv and 'INFUSION_UPDATE_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Infusion update review did not complete.',flush=True)
        if '--range-settings-review' in sys.argv and 'RANGE_SETTINGS_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Range and Farm settings review did not complete.',flush=True)
        if '--quarry-lining-review' in sys.argv and 'QUARRY_LINING_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--worker-menu-review' in sys.argv and 'WORKER_MENU_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--survival-recovery-review' in sys.argv and 'SURVIVAL_RECOVERY_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--settlement-recovery-review' in sys.argv and any(marker not in LOG.read_text(encoding='utf-8',errors='replace') for marker in ['SETTLEMENT_RECOVERY_COMPLETE', 'SETTLEMENT_PLACEMENT_COMPLETE']): result=1
        if any(a in sys.argv for a in ['--mourning-audio-review','--mourning-audio-observer']) and 'MOURNING_AUDIO_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--mourning-review' in sys.argv and 'MOURNING_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--infrastructure-review' in sys.argv and 'INFRASTRUCTURE_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--quarry-elevator-review' in sys.argv and 'QUARRY_ELEVATOR_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--elevator-host' in sys.argv and any(marker not in LOG.read_text(encoding='utf-8',errors='replace') for marker in ['QUARRY_ELEVATOR_REVIEW_COMPLETE', 'ELEVATOR_MULTIPLAYER_COMPLETE', 'ELEVATOR_RENDER_COMPLETE']): result=1
        if '--elevator-observer' in sys.argv and any(marker not in LOG.read_text(encoding='utf-8',errors='replace') for marker in ['ELEVATOR_OBSERVER_COMPLETE', 'ELEVATOR_RENDER_COMPLETE']): result=1
        if '--quarry-burst-review' in sys.argv and 'QUARRY_BURST_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Quarry and burst review did not complete.',flush=True)
        if '--town-visual-review' in sys.argv and 'TOWN_VISUAL_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Town visual review did not complete.',flush=True)
        if '--handbook-catalog-review' in sys.argv and 'HANDBOOK_CATALOG_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Handbook catalog review did not complete.',flush=True)
        if '--ore-glow-review' in sys.argv and 'ORE_GLOW_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Ore glow review did not complete.',flush=True)
        if '--machine-review' in sys.argv and 'MACHINE_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Machine review did not complete.',flush=True)
        if '--building-menu-review' in sys.argv and 'BUILDING_MENU_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
        if '--worksite-review' in sys.argv and 'AUTOMATONS_WORKSITE_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Worksite review did not complete.',flush=True)
        if '--ghost-review' in sys.argv and 'AUTOMATONS_GHOST_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
            print('Ghost placement review did not complete.',flush=True)
        if '--pedestal-review' in sys.argv and 'AUTOMATONS_PEDESTAL_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
        if '--terrain-review' in sys.argv and 'TERRAIN_REVIEW_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'): result=1
        if '--housing-review' in sys.argv and 'AUTOMATONS_HOUSING_VISUAL_COMPLETE' not in LOG.read_text(encoding='utf-8',errors='replace'):
            result=1
finally:
    if '--isolated' not in sys.argv:
        if original is not None:options.write_bytes(original)
        elif options.exists():options.unlink()
        # Restore only the live-instance mode; isolated copies are retained evidence.
        if target.exists():target.unlink()
        for old in original_mods:shutil.copy2(backup/old.name,old)
sys.exit(result)
