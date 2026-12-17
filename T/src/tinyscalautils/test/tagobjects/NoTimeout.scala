package tinyscalautils.test.tagobjects

import org.scalatest.Tag

/** An infinite timeout, interpreted by `TestTimeouts` and grading suites. Combining this with
  * another timeout tag is a configuration error. Internally, it uses `Span.Max`.
  *
  * @see
  *   [[tinyscalautils.test.mixins.TestTimeouts]]
  *
  * @see
  *   [[org.scalatest.time.Span]]
  *
  * @since 1.2
  */
object NoTimeout extends Tag("tinyscalautils.test.tags.NoTimeout")
