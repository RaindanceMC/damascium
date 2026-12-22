#!/usr/bin/env python3
"""Hot methods of one thread from a JFR file: tools/hot.py file.jfr "Render thread" [prefix]"""
import subprocess, re, sys, collections
out = subprocess.run(['/usr/lib/jvm/java-21-openjdk/bin/jfr', 'print', '--stack-depth', '64', '--events', 'jdk.ExecutionSample,jdk.NativeMethodSample', sys.argv[1]], capture_output=True, text=True).stdout
thread, prefix = sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None
own, total, n = collections.Counter(), collections.Counter(), 0
for event in out.split('\n\n'):
    m = re.search(r'sampledThread = "([^"]+)"', event)
    if not m or not m[1].startswith(thread): continue
    frames = [re.sub(r'\(.*', '', l.strip()) for l in event[event.find('stackTrace'):].split('\n')[1:] if 'line:' in l or '(' in l]
    if not frames: continue
    n += 1
    own[frames[0]] += 1
    for f in set(frames):
        if prefix is None or prefix in f: total[f] += 1
print(f'{n} samples'); print('-- self')
for k, v in own.most_common(18): print(f'{100*v/n:5.1f}% {k}')
print('-- inclusive')
for k, v in total.most_common(60): print(f'{100*v/n:5.1f}% {k}')
