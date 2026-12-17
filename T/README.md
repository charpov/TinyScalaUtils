# ScalaTest helpers

`T` continues to use ScalaTest and Scalactic. Sample tests can remain ordinary ScalaTest suites;
the grading mixin supplies point accounting, interrupting timeouts, and the existing failure tags.

## Timeouts

`tinyscalautils.test.mixins.TestTimeouts` replaces `DualTimeLimits`. It gives untagged tests a
one-second default, customizable with `override def defaultTimeout: Double`. Other tags do not
change this default, including ScalaTest's `Slow` tag.

```scala
import org.scalactic.Prettifier
import org.scalatest.Tag
import org.scalatest.funsuite.AnyFunSuite
import tinyscalautils.test.grading.{ Grading, gradingPrettifier }
import tinyscalautils.test.tagobjects.{ NoTimeout, Timeout }
import tinyscalautils.test.tagobjects.Points.{ point, points }

open class SampleTests(using Prettifier) extends AnyFunSuite:
   def slow: Tag = Timeout(3.0)

   test("ordinary") { assert(1 + 1 == 2) }
   test("expensive", slow, 2.points) { assert(List(1, 2).sum == 3) }
   test("unlimited", NoTimeout, 0.point) { assert(true) }

class SampleGradingSuite
    extends SampleTests(using gradingPrettifier)
    with Grading(20.points):
   override def defaultTimeout = 2.0
   override def slow: Tag = Timeout(10.0)
```

Tags are ordinary ScalaTest tags; names such as `slow` can vary between suites. Use `def` or
`lazy val` for overridable tags: test registration in a superclass can access an overriding
ordinary `val` before its initialization. A test with multiple distinct timeout tags is canceled
as a configuration error, including `NoTimeout` combined with `Timeout`. Durations must be
positive and finite; use `NoTimeout` for unlimited tests, represented by ScalaTest's `Span.Max`.

`Grading` includes `TestTimeouts`. A plain sample suite does not enforce timeout tags, but can
mix in `TestTimeouts` explicitly. Scoped ScalaTest timeouts also remain available independently:

```scala
import org.scalatest.concurrent.{ ThreadSignaler, TimeLimits }
import org.scalactic.Prettifier
import org.scalatest.enablers.Timed
import org.scalatest.time.SpanSugar.*

TimeLimits.failAfter(0.5.seconds) {
   Thread.sleep(100)
}(using ThreadSignaler, Prettifier.default, summon[Timed[Unit]])
```

Ordinary tests run on the runner thread. Timeouts use ScalaTest's `ThreadSignaler`, including
its existing race between timer delivery and completion. Interruption is cooperative. The
explicit `Async` tag and annotation remain available in grading suites to run selected test
bodies through `runAsync` on Tiny's shared execution context.

## Points and groups

Test weights are nonnegative integers, defaulting to one. Use `0.point`, `1.point`, `2.points`,
and so on; `pt` and `pts` remain aliases. Integer weights embedded in test names, such as
`"example [3pts]"`, also remain supported. Conflicting point specifications retain the previous
behavior: a warning and the default test weight of one.

`Grader.totalWeight` is an `Int`; `Grader.grade` is a `Double` fraction between zero and one.

`Grading` without a weight totals the weights of passing and failing tests. Ignored and canceled
tests do not affect the grade. `Grading(20.points)` assigns the suite an explicit weight in its
parent group, independently of its internal test weights. `Grading(0.point)` gives a real zero
weight; its tests still run and failures are reported.

```scala
import tinyscalautils.test.grading.GradingSuites

val combined = GradingSuites(new SampleGradingSuite, new SampleGradingSuite)
val scaled = GradingSuites(40.points)(combined)
val zero = GradingSuites(0.point)(scaled)
```

A group without an explicit weight totals its children's weights. Groups can nest and accept
parameterized suite instances. Override `suiteName` to distinguish instances in reports. The
standalone `GraderApp` continues to execute suites in order and honor `failed_tests.txt`.
All-zero or empty grades use a ratio of one and contribute zero points to their parent.

## Assertions and diagnostics

ScalaTest/Scalactic assertions, `===`, numeric tolerance syntax, and Tiny's existing assertion
helpers remain available. Conversion-aware equality helpers are a [TODO](../todo.md#conversion-aware-equality-helpers).

Select grading prettifiers explicitly, as in the constructor example above, or through a
package-level given. ScalaTest resolves the implicit prettifier when an assertion is compiled;
mixing `Grading` into a subclass cannot change that selection in inherited test code. The existing
`gradingPrettifier`, `noAnalysis`, `bypass`/`byPass`, and `TruncatingPrettifier` remain available.

## Migration from 1.x

- Replace `shortTimeLimit` with `defaultTimeout` in seconds, and replace `longTimeLimit`/`Slow`
  timeout categories with locally named `Timeout` tags.
- Replace numeric suite/group weights with point values: `Grading(20.points)` and
  `GradingSuites(40.points)(...)`. Fractional weights are no longer supported.
- Deprecated `RunnerFactory`, the deprecated Tiny `Fast` tag, the deprecated
  `AssertionFutureConversion`, and the deprecated callback form of `gradingPrettifier` are removed.
  The nondeprecated `gradingPrettifier` is retained.

`SilentTests` remains available: it suppresses test output to stdout while preserving stderr.
