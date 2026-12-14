package tinyscalautils.test.grading

import munit.{FunSuite, Tag}
import scala.concurrent.{Await, Future}
import scala.concurrent.duration.Duration
import scala.util.control.NonFatal
import tinyscalautils.test.assertions.{Assertions, Diagnostics}
import tinyscalautils.test.tagobjects.Timeout
import tinyscalautils.test.threads.failAfter

trait Grading extends FunSuite, Assertions, GradingNode:
   def name: String = getClass.getSimpleName.stripSuffix("$")
   def tags: Set[Tag] = Set.empty
   def defaultTimeout: Double = 1.0
   override protected def useDiffs: Boolean = false
   override def munitTimeout: Duration = Duration.Inf

   override def munitTests(): Seq[munit.Test] = super.munitTests().map: test =>
      test.withBody: () =>
         try
            val value = Diagnostics.grading.withValue(true):
               if FailedTests.active.value(test.name) then
                  fail("test name in failed_tests.txt")(using test.location)
               val limits = test.tags.collect { case t: Timeout => t.seconds }.toList
               val seconds = limits match
                  case Nil      => defaultTimeout
                  case n :: Nil => n
                  case _        => throw IllegalArgumentException("conflicting timeout tags")
               failAfter(seconds)(Await.result(test.body(), Duration.Inf))(using test.location)
            Future.successful(value)
         catch
            case ex: InterruptedException => Future.failed(RuntimeException("test interrupted", ex))
            case NonFatal(ex)              => Future.failed(ex)
