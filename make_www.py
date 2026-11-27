# Regenerates www/index.html from the published single-file game (cubix.html).
import re,sys,os
src_path=sys.argv[1] if len(sys.argv)>1 else '../../cubix.html'
src=open(src_path).read()
title=re.search(r'<title>(.*?)</title>',src).group(1)
body=src.replace('<title>'+title+'</title>','').replace('<meta name="claude:viewport-fit-sides" content="cover">','')
head='''<!doctype html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover,user-scalable=no">
<meta name="theme-color" content="#0c0f1f">
<title>%s</title>
</head>
<body>
''' % title
os.makedirs('www',exist_ok=True)
open('www/index.html','w').write(head+body+'\n</body>\n</html>\n')
print('www/index.html written')
