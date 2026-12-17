package tinyscalautils.test.mixins

import org.scalatest.concurrent.{ Signaler, ThreadSignaler, TimeLimitedTests }
import org.scalatest.time.{ Seconds, Span }
import org.scalatest.{ Canceled, Outcome, TestSuite }
import tinyscalautils.assertions.requiring
import tinyscalautils.test.tagobjects.{ NoTimeout, Timeout }
import tinyscalautils.text.plural

/** Interrupting time limits for synchronous ScalaTest tests. Tests without a timeout tag use
  * `defaultTimeout`, in seconds. `Timeout` tags supply individual limits, and `NoTimeout` disables
  * the limit. Unrelated tags do not affect timeouts; conflicting timeout tags cancel the test.
  *
  * Test bodies run on the runner thread, using ScalaTest's `ThreadSignaler` on timeout. As with
  * ScalaTest's own time limits, interruption is cooperative and timer delivery can race completion.
  *
  * @since 2.0
  */
trait TestTimeouts extends TimeLimitedTests:
   self: TestSuite =>

   /** Default timeout in seconds; must be positive and finite. */
   def defaultTimeout: Double = 1.0

   override val defaultTestSignaler: Signaler = ThreadSignaler

   private var currentTimeout = Double.PositiveInfinity

   final def timeLimit: Span =
      currentTimeout match
         case Double.PositiveInfinity => Span.Max
         case seconds                 => Span(seconds, Seconds)

   private def limitFor(tags: Set[String]): Double =
      val timeouts = tags.toSeq.collect:
         case NoTimeout.name                               => Double.PositiveInfinity
         case s"$prefix($value)" if prefix == Timeout.name => value.toDouble

      timeouts match
         case Seq() =>
            defaultTimeout.requiring(
              seconds => seconds > 0.0 && seconds.isFinite,
              s"default timeout must be positive and finite, not $defaultTimeout"
            )
         case Seq(seconds) => seconds
         case multiple     =>
            val message = multiple
               .map:
                  case Double.PositiveInfinity => "NoTimeout"
                  case seconds                 => s"$seconds ${plural(seconds, "second")}"
               .sorted
               .mkString(", ")
            throw IllegalArgumentException(s"conflicting timeout tags: $message")

   abstract override def withFixture(test: NoArgTest): Outcome =
      try currentTimeout = limitFor(test.tags)
      catch case e: IllegalArgumentException => return Canceled(e.getMessage)
      super.withFixture(test)
