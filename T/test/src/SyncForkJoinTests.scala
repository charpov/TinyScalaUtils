import munit.FunSuite

import java.util.concurrent.atomic.AtomicInteger
import tinyscalautils.test.threads.syncForkJoin
import tinyscalautils.threads.Executors.global
import tinyscalautils.timing.delay

class SyncForkJoinTests extends FunSuite:
   test("syncForkJoin") {
      val sum = AtomicInteger()
      assertEqualsDouble(syncForkJoin(1 to 10) { i =>
         delay(1.0)(sum.addAndGet(i))
      }, 1.0, 0.1)
      assert(sum.get == 55)
   }
