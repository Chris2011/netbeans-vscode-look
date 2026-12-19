#!/usr/bin/env python3
"""Builds the tree-sitter grammars of grammars.txt as one library each, for the machine this runs on.

    python grammars/build.py <folder for the sources> [language ...]

Sources are fetched at the pinned commits. The libraries go to the resources of the plugin:
grammars/<os>-<arch>/<language>.<dll|so|dylib>. Windows: Visual Studio Build Tools; else: cc.
"""
import os
import platform
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RESOURCES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'io', 'github', 'chris2011', 'netbeans', 'plugins',
                         'vscodelook', 'structure', 'grammars')


def target():
    system = {'Windows': ('windows', 'dll'), 'Darwin': ('macos', 'dylib'), 'Linux': ('linux', 'so')}[platform.system()]
    arch = {'amd64': 'x64', 'x86_64': 'x64', 'arm64': 'aarch64', 'aarch64': 'aarch64'}[platform.machine().lower()]
    return system[0] + '-' + arch, system[1]


def visual_studio():
    """The environment of the 64 bit compiler."""
    vswhere = os.path.join(os.environ['ProgramFiles(x86)'], 'Microsoft Visual Studio', 'Installer', 'vswhere.exe')
    for path in subprocess.check_output([vswhere, '-products', '*', '-property', 'installationPath'], text=True).split('\n'):
        bat = os.path.join(path.strip(), 'VC', 'Auxiliary', 'Build', 'vcvars64.bat')
        if path.strip() and os.path.exists(bat):
            out = subprocess.check_output(f'"{bat}" >nul && set', shell=True, text=True, errors='replace')
            env = dict(line.split('=', 1) for line in out.splitlines() if '=' in line)
            if shutil.which('cl', path=env.get('PATH') or env.get('Path')):
                return env
    sys.exit('No Visual Studio Build Tools with C++ found')


def fetch(repository, commit, folder):
    if not os.path.isdir(os.path.join(folder, '.git')):
        subprocess.check_call(['git', 'init', '-q', folder])
        subprocess.check_call(['git', '-C', folder, 'config', 'core.longpaths', 'true'])
    has = subprocess.run(['git', '-C', folder, 'cat-file', '-e', commit], capture_output=True).returncode == 0
    if not has:
        subprocess.check_call(['git', '-C', folder, 'fetch', '-q', '--depth', '1', 'https://github.com/' + repository, commit])
    subprocess.check_call(['git', '-C', folder, '-c', 'advice.detachedHead=false', 'checkout', '-q', commit])


def main():
    sources = os.path.abspath(sys.argv[1])
    only = sys.argv[2:]
    name, ext = target()
    out = os.path.abspath(os.path.join(RESOURCES, name))
    os.makedirs(out, exist_ok=True)
    env = visual_studio() if ext == 'dll' else None
    for line in open(os.path.join(HERE, 'grammars.txt'), encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        language, repository, commit, _tag, path, _license = line.split()
        if only and language not in only:
            continue
        folder = os.path.join(sources, repository.split('/tree-sitter-')[1])
        fetch(repository, commit, folder)
        src = os.path.join(folder, *path.split('/'))
        files = [f for f in (os.path.join(src, 'parser.c'), os.path.join(src, 'scanner.c')) if os.path.exists(f)]
        lib = os.path.join(out, language + '.' + ext)
        work = os.path.join(sources, 'build', language)
        os.makedirs(work, exist_ok=True)
        if ext == 'dll':
            # /MT: needs no Visual C++ runtime on the user's machine; /Brepro: the same bytes each time
            cmd = [shutil.which('cl', path=env.get('PATH') or env.get('Path')), '/nologo', '/LD', '/O1', '/MT', '/utf-8', '/w', '/I' + src, *files, '/Fe:' + lib,
                   '/link', '/NOIMPLIB', '/NOEXP', '/Brepro', '/INCREMENTAL:NO']
        else:
            cmd = ['cc', '-shared', '-fPIC', '-Os', '-std=c11', '-w', '-I' + src, *files, '-o', lib]
        subprocess.check_call(cmd, cwd=work, env=env, stdout=subprocess.DEVNULL)
        if ext == 'so':
            subprocess.check_call(['strip', lib])
        print(f'{language:<12} {os.path.getsize(lib) // 1024:>6} KB', flush=True)


main()
