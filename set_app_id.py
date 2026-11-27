#!/usr/bin/env python3
"""Change the application id everywhere. Do this BEFORE the first store upload: the id can never change afterwards.
Usage: python3 set_app_id.py com.yourname.cubix"""
import sys,re,os,shutil
new=sys.argv[1] if len(sys.argv)>1 else None
if not new or not re.fullmatch(r'[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+',new):
    sys.exit('Give a valid id such as com.yourname.cubix (lowercase, dots, at least two parts).')
import json
old=json.load(open('capacitor.config.json'))['appId']
files=['capacitor.config.json','android/app/build.gradle','android/app/src/main/assets/capacitor.config.json','android/app/src/main/res/values/strings.xml','android/app/src/main/java/%s/MainActivity.java'%old.replace('.','/')]
for f in files:
    if os.path.exists(f):
        t=open(f).read().replace(old,new); open(f,'w').write(t)
src='android/app/src/main/java/'+old.replace('.','/'); dst='android/app/src/main/java/'+new.replace('.','/')
if os.path.isdir(src) and src!=dst:
    os.makedirs(dst,exist_ok=True)
    for n in os.listdir(src): shutil.move(os.path.join(src,n),os.path.join(dst,n))
    p=src
    while p!='android/app/src/main/java' and not os.listdir(p): os.rmdir(p); p=os.path.dirname(p)
if old==new: sys.exit('Already '+new)
print('app id is now',new,'- run: npx cap sync android')
