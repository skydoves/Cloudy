# probe.py main|new: puts the counters of the measurement into the library
import sys, re
C='cloudy/src/commonMain/kotlin/com/skydoves/cloudy/internal/'
f=C+'SkySnapshotCache.kt'; s=open(f).read()
def r(a,b):
    global s
    assert s.count(a)==1,(a,s.count(a)); s=s.replace(a,b)
s,n=re.subn(r'    val job = (withoutLayeredOverlays.*?\n    \})\n    slot\.job = job',r'    val job = CaptureProbe.timed { \1 }\n    slot.job = job',s,flags=re.S); assert n==1
if sys.argv[1]=='new':
    r('if (hasLayeredOverlays && replaysDrawings() &&','if (hasLayeredOverlays && CaptureProbe.mode == 1 && replaysDrawings() &&')
open(f,'w').write(s)
if sys.argv[1]=='new':
    f=C+'SkyModifierNode.kt'; s=open(f).read()
    r('if (recordedSky.contentVersion != recordedSky.recordedVersion) compareBeforeCapture(layer)','if (recordedSky.contentVersion != recordedSky.recordedVersion) CaptureProbe.compared { compareBeforeCapture(layer) }')
    open(f,'w').write(s)
lic=s.split('package ')[0]
open(C+'CaptureProbe.kt','w').write(lic+'''package com.skydoves.cloudy.internal

import kotlin.time.TimeSource

/** Temporary, for a measurement in CI. */
internal object CaptureProbe {
  var mode = 1
  var captures = 0
  var nanos = 0L
  var compareNanos = 0L

  inline fun <T> timed(block: () -> T): T {
    val start = TimeSource.Monotonic.markNow()
    return block().also {
      captures++
      nanos += start.elapsedNow().inWholeNanoseconds
    }
  }

  inline fun <T> compared(block: () -> T): T {
    val start = TimeSource.Monotonic.markNow()
    return block().also { compareNanos += start.elapsedNow().inWholeNanoseconds }
  }
}
''')
