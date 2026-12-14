package tinyscalautils.test.threads

import scala.language.adhocExtensions
import java.util.concurrent.{ScheduledThreadPoolExecutor, ThreadFactory, TimeUnit}
import munit.{FailException, Location}
import tinyscalautils.control.noStackOverflow

final class TimeoutException(val seconds: Double)(using Location)
    extends FailException(s"test timed out after $seconds seconds", summon[Location])

private val timer =
   val factory: ThreadFactory = task =>
      val thread = Thread(task, "tiny-test-timeouts")
      thread.setDaemon(true)
      thread
   val executor = ScheduledThreadPoolExecutor(1, factory)
   executor.setRemoveOnCancelPolicy(true)
   executor

def failAfter[A](seconds: Double)(body: => A)(using Location): A =
   require(seconds > 0.0, "timeout must be positive")
   if seconds.isPosInfinity then noStackOverflow(body)
   else
      val thread = Thread.currentThread()
      val interrupted = thread.isInterrupted
      val lock = Object()
      var armed = true
      var expired = false
      val start = System.nanoTime()
      val nanos = math.max(1L, (seconds * 1E9).toLong)
      val task = timer.schedule(
        new Runnable:
           def run(): Unit = lock.synchronized:
              if armed then
                 expired = true
                 thread.interrupt()
        , nanos, TimeUnit.NANOSECONDS
      )
      // Completion waits for any in-flight interrupt before this thread can be reused.
      def finish(): Boolean = lock.synchronized:
         armed = false
         task.cancel(false)
         if expired && !interrupted then Thread.interrupted()
         expired || System.nanoTime() - start >= nanos
      val result =
         try Right(noStackOverflow(body))
         catch case ex: Throwable => Left(ex)
      if finish() then throw TimeoutException(seconds)
      result match
         case Right(value) => value
         case Left(ex)     => throw ex
