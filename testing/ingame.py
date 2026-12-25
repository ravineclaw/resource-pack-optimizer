"""Starts the built jar in the real game, runs the self-test and prints one line per run.

python testing/ingame.py                    every release
python testing/ingame.py 1.21.1 1.21.8      only these
python testing/ingame.py --mods 1.21.8      with the newest Sodium and Fabric API from Modrinth, add --loader if they need a newer one
python testing/ingame.py --api 1.21.8       with Fabric API alone
python testing/ingame.py --off 1.21.8       with all changes of the mod turned off, to compare
python testing/ingame.py --repeat 5 1.21.8  several times, for problems that don't always happen

The game opens a window, makes a world, changes packs, compares screenshots, leaves and quits. That takes about 2 minutes.
Logs are in build/ingame. If a game stops responding, its threads are saved next to the log before it is closed.
Needs a JDK in JAVA_HOME or on the PATH for jps and jstack.
"""
import argparse
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'build' / 'ingame'
WINDOWS = os.name == 'nt'
TAG = f'ingame{os.getpid()}'
QUIET = 90
LIMIT = 900
EXPECTED = {'CHUNKS OK': 13, 'OLDER PACK OK': 1, 'DISCONNECT OK': 1, '[selftest] done': 1}
BAD = re.compile(
    r'WRONG|\[selftest\] failed|Mixin apply for mod resource_pack|InvalidInjection|FormattedException'
    r'|NTSTATUS|SIGSEGV|chunks still not built'
)
NOTE = re.compile(r'Not reusing|the normal way')
REFUSED = re.compile(r'^\s*- .*(requires|incompatible with)')


def releases():
    found = {}
    for folder in (ROOT / 'ranges').iterdir():
        if not (folder / 'build.gradle').is_file():
            continue
        ends = folder.name.split('-')
        first, last = ends[0], ends[-1]
        base = '.'.join(first.split('.')[:2])

        def patch(version):
            return int(version[len(base) + 1:] or 0)

        for number in range(patch(first), patch(last) + 1):
            found[base if number == 0 else f'{base}.{number}'] = folder.name
    return dict(sorted(found.items(), key=lambda item: [int(part) for part in item[0].split('.')]))


def gradle(*arguments, **options):
    wrapper = ROOT / ('gradlew.bat' if WINDOWS else 'gradlew')
    return subprocess.Popen([str(wrapper), *arguments, '--console=plain'], cwd=ROOT, stderr=subprocess.STDOUT, **options)


def jdk(tool):
    home = os.environ.get('JAVA_HOME')
    path = Path(home) / 'bin' / (tool + ('.exe' if WINDOWS else '')) if home else None
    return str(path) if path and path.is_file() else shutil.which(tool) or sys.exit(f'{tool} not found, set JAVA_HOME to a JDK')


def game():
    listed = subprocess.run([jdk('jps'), '-lv'], capture_output=True, text=True, errors='replace').stdout
    found = [line.split()[0] for line in listed.splitlines() if 'KnotClient' in line and f'selftest.tag={TAG}' in line]
    return found[0] if len(found) == 1 else None


def stop(pid):
    if WINDOWS:
        subprocess.run(['taskkill', '/F', '/PID', pid], capture_output=True)
    else:
        os.kill(int(pid), signal.SIGKILL)


def fetch(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': 'mod-test/1.0'}), timeout=60).read()


def add_mods(release, folder, projects):
    folder.mkdir(parents=True, exist_ok=True)
    names = []
    for project in projects:
        query = urllib.parse.urlencode({'loaders': '["fabric"]', 'game_versions': json.dumps([release])})
        versions = json.loads(fetch(f'https://api.modrinth.com/v2/project/{project}/version?{query}'))
        if not versions:
            names.append(f'no {project}')
            continue
        newest = max(versions, key=lambda version: (version['version_type'] == 'release', version['date_published']))
        file = next((file for file in newest['files'] if file['primary']), newest['files'][0])
        if not re.fullmatch(r'[\w.+-]+\.jar', file['filename']):
            sys.exit(f'Unexpected file name {file["filename"]!r}')
        if not (folder / file['filename']).exists():
            (folder / file['filename']).write_bytes(fetch(file['url']))
        names.append(file['filename'])
    return names


def run(release, module, jar, name, arguments, extra):
    directory = OUT / name
    directory.mkdir(parents=True, exist_ok=True)
    options = directory / 'options.txt'
    if not options.exists():
        options.write_text('onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\n')
    projects = ['fabric-api', 'sodium'] if arguments.mods else ['fabric-api'] if arguments.api else []
    if projects:
        print('  ' + ', '.join(add_mods(release, directory / 'mods', projects)))

    log = OUT / f'{name}.log'
    threads = OUT / f'{name}-threads.txt'
    threads.unlink(missing_ok=True)
    start = time.time()
    with log.open('w', encoding='utf-8') as output:
        process = gradle(
            f':ranges:{module}:rpoProdClient', '--rerun', f'-PrpoJar={jar}', f'-PrpoMinecraft={release}',
            f'-PrpoRunDir={directory}', f'-PrpoTag={TAG}', *extra, stdout=output
        )
        size, changed = 0, start
        while process.poll() is None:
            time.sleep(3)
            now = log.stat().st_size
            if now != size:
                size, changed = now, time.time()
            pid = game()
            if pid and 'FormattedException' in log.read_text(encoding='utf-8', errors='replace'):
                stop(pid)
            elif pid and (time.time() - changed > QUIET or time.time() - start > LIMIT):
                dump = subprocess.run([jdk('jstack'), '-l', pid], capture_output=True, text=True, errors='replace')
                threads.write_text(dump.stdout + dump.stderr, encoding='utf-8')
                stop(pid)
            elif time.time() - start > 2 * LIMIT:
                process.kill()
        process.wait()

    text = log.read_text(encoding='utf-8', errors='replace')
    counts = {key: text.count(key) for key in EXPECTED}
    problems = [f'{key} {counts[key]} of {wanted}' for key, wanted in EXPECTED.items() if counts[key] < wanted]
    problems += sorted({re.sub(r'^\[[\d:]+\] ', '', line.strip())[:220] for line in text.splitlines() if BAD.search(line)})
    problems += [line.strip()[:220] for line in text.splitlines() if REFUSED.search(line) and 'resource_pack_optimizer_impl' not in line]
    if threads.exists():
        problems.append(f'stopped responding, see {threads.relative_to(ROOT)}')
    print(f'{"FAILED" if problems else "ok":7}{name:16}{time.time() - start:5.0f} s', flush=True)
    for line in problems + sorted({line.split(']: ', 1)[-1][:220] for line in text.splitlines() if NOTE.search(line)}):
        print('       ' + line, flush=True)
    return not problems


def main():
    known = releases()
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('releases', nargs='*', metavar='release', help='all if left out')
    parser.add_argument('--mods', action='store_true')
    parser.add_argument('--api', action='store_true')
    parser.add_argument('--off', action='store_true')
    parser.add_argument('--repeat', type=int, default=1)
    parser.add_argument('--loader', help='Fabric Loader version')
    arguments = parser.parse_args()
    unknown = [release for release in arguments.releases if release not in known]
    if unknown:
        sys.exit(f'Unknown: {", ".join(unknown)}. Known: {", ".join(known)}')

    jdk('jps')
    OUT.mkdir(parents=True, exist_ok=True)
    line = next(folder.name for folder in (ROOT / 'bundles').iterdir() if (folder / 'build.gradle').is_file())
    if gradle(f':bundles:{line}:bundle', '--quiet').wait():
        sys.exit('The build failed')

    version = re.search(r'^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1].strip()
    extra = (['-PrpoDisable'] if arguments.off else []) + ([f'-Ploader_version={arguments.loader}'] if arguments.loader else [])
    jar = ROOT / 'build' / 'release' / f'resource-pack-optimizer-{version}+mc{line}.jar'
    passed = []
    for release in arguments.releases or known:
        name = release + ('-mods' if arguments.mods else '-api' if arguments.api else '') + ('-off' if arguments.off else '')
        for _ in range(arguments.repeat):
            passed.append(run(release, known[release], jar, name, arguments, extra))
    print(f'{sum(passed)} of {len(passed)} passed')
    sys.exit(0 if all(passed) else 1)


if __name__ == '__main__':
    main()
