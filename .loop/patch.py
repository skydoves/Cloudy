import sys
R='cloudy/src/androidMain/kotlin/com/skydoves/cloudy/internal/'
def edit(f,*reps):
    s=open(R+f).read()
    for a,b in reps:
        assert s.count(a)==1,(f,a,s.count(a)); s=s.replace(a,b)
    open(R+f,'w').write(s)
if sys.argv[1]=='quiet':
    edit('LegacyBackdropBlurrer.kt',('''        lastState = CloudyState.Loading
        blurJob''','''        val shown = blurred!!.key.params
        if (shown.radius != params.radius || shown.progressive != params.progressive || shown.size != params.size) {
          lastState = CloudyState.Loading
        }
        blurJob'''))
    edit('LegacyForegroundBlurrer.kt',('''    lastState = CloudyState.Loading
''','''    if (validCache == null || settledRadius != radius) lastState = CloudyState.Loading
'''))
elif sys.argv[1]=='same':
    edit('LegacyBackdropBlurrer.kt',('''    result.onSuccess { bitmap ->
''','''    result.onSuccess { bitmap ->
      val old = blurred
      if (old != null && old.bitmap.bitmap.sameAs(bitmap)) {
        bitmap.recycle()
        blurred = Blurred(key, old.bitmap, region)
        failedKey = null
        lastState = CloudyState.Success.Captured(old.bitmap)
        return@onSuccess
      }
'''))

elif sys.argv[1]=='log':
    edit('LegacyForegroundBlurrer.kt',("    owner?.effect?.onContentDrawn()\n","""    val comparing = drawContext.canvas.isComparing
    android.util.Log.i("StateLoop", "content ran, comparing=$comparing")
    owner?.effect?.onContentDrawn()
"""))
elif sys.argv[1]=='guard':
    edit('LegacyForegroundBlurrer.kt',("    owner?.effect?.onContentDrawn()\n","    if (!comparing) owner?.effect?.onContentDrawn()\n"))
