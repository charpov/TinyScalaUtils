package tinyscalautils.test.tagobjects

import org.scalatest.Tag
import tinyscalautils.assertions.require

/** A per-test timeout in seconds, interpreted by `TestTimeouts` and grading suites. Suites can
  * define any number of locally named tags, for example `def slow: Tag = Timeout(3.0)`.
  *
  * @param seconds
  *   the desired timeout, in seconds (must be positive and finite)
  *
  * @see
  *   [[tinyscalautils.test.mixins.TestTimeouts]]
  *
  * @since 1.1
  */
final class Timeout(seconds: Double) extends Tag(s"${Timeout.name}($seconds)"):
   require(seconds > 0.0 && seconds.isFinite, s"timeout must be positive and finite, not $seconds")

/** Companion object. */
object Timeout:
   /** Common prefix to all `Timeout` tags: `"tinyscalautils.test.tags.Timeout"`. */
   val name: String = "tinyscalautils.test.tags.Timeout"
