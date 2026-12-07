- define an operator that calculates f(f(f(...f(x)))) with n calls to f.

- implement fast loops.

- implement softer shutdown in grading app, something along those line:
    ```java
    static void after(long millis, Runnable action) {
      Thread thread = new Thread(() -> {
          try {
              Thread.sleep(millis);
          } catch (InterruptedException ignored) {
          }
          action.run();
      });
      thread.setDaemon(true);
      thread.start();
    }
    
    // Arm the hard deadline first.
    after(15_000, () -> Runtime.getRuntime().halt(1));
    after(10_000, () -> System.exit(0));

    requestWorkersToStop();
    // Return from main.
    ```

- define `assuming` (or `requiring`) similar to `ensuring`:
     ```scala
     val first = list.requiring(_.nonEmpty).head
     ````

## Port the testing library to MUnit

- Replace the ScalaTest/Scalactic implementation of `T` with MUnit support.
  Keep dependencies limited; accept MUnit's existing JVM dependency on JUnit,
  but avoid adding a separate JUnit-based public API.
- Drop `SilentTests`. Review deprecated ScalaTest-specific helpers rather than
  automatically reproducing them.

### Interrupting timeouts

- Define a suite-wide default timeout for tests with no timeout tag. Ignore
  unrelated tags, such as point-value tags, when selecting a timeout.
- Use `Timeout(seconds)` tags carrying their own duration. Suites can define
  any number of locally named values, without a category-to-duration table:
  ```scala
  def slow: Tag = Timeout(3.0)
  def verySlow: Tag = Timeout(10.0)

  test("T1") { /* uses the suite default */ }
  test("T2".tag(slow)) { /* uses 3 seconds */ }
  test("T3".tag(verySlow)) { /* uses 10 seconds */ }
  test("T4".tag(NoTimeout)) { /* no timeout */ }
  ```
- Make `Timeout` a subtype of `munit.Tag` and include the duration in tag
  identity, so distinct values remain distinguishable even when exposed as
  `Tag`. One timeout tag selects its duration; multiple distinct timeout tags
  are a configuration error. Reject zero, negative, and NaN durations.
- Provide a standard `NoTimeout` object representing an infinite timeout;
  treat it as a timeout tag for conflict detection rather than as an override
  of other timeout tags.
- Keep native MUnit `.tag(...)` syntax so sample tests remain plain MUnit
  suites. The grading layer interprets timeout tags automatically; standalone
  `failAfter` remains usable in plain sample suites.
- Names such as `slow` are ordinary suite members and can vary between suites
  or be overridden in grading subclasses. Recommend `def` or `lazy val` for
  overridable tags, without dependencies on uninitialized subclass fields.
  `.tag(slow)` evaluates during test registration in superclass construction;
  an overriding ordinary `val` can therefore be read before initialization.
  Collecting registered tests later does not defer that evaluation.
- Disable MUnit's built-in timeout and wrap synchronous test evaluation with
  our own interrupting timeout, using MUnit's test transforms.
- Run test bodies directly on the existing runner thread. Do not create a
  worker thread per test or require an `Async` tag.
- Use one shared scheduled executor to interrupt the current test thread at
  the deadline. Once the deadline fires, report a timeout failure regardless
  of whether the body subsequently returns normally or throws.
- Coordinate timer delivery and completion so a late interrupt cannot reach
  cleanup or the next test. Disarm the timer and clean up timeout-induced
  interrupt status before returning control to MUnit.
- Do not attempt to stop interrupt-ignoring code forcibly or propagate
  interruption to arbitrary threads/futures created by a test.
- Let normal per-test cleanup run after the body returns or unwinds, rather
  than launching cleanup concurrently when the timer fires. Verify the exact
  fixture boundary in the MUnit integration.
- Provide an explicit scoped `failAfter` using the same mechanism. Coordinate
  nested deadlines so an inner scope cannot cancel or extend an outer deadline.
- Validate interruption, timeout-result precedence, cleanup, nested scopes,
  and repeated timeout/success pairs on a reused runner thread.

### Equality and assertions

- Do not provide `===`; use conversion-aware equality assertions instead.
- Extend MUnit's existing `assertEquals(actual, expected)` through
  `munit.Compare[A, B]`, using a user-supplied `Conversion[B, A]` explicitly.
  Preserve ordinary comparisons when the types already conform; verify
  implicit-instance precedence and failure diagnostics.
- Add `assertEquals(actual)(expected)` as an overload with the same semantics
  as the current `assertExpr`. Retaining `assertExpr` as an alias is optional.
- Add `assertResult(expected)(actual)`, keeping `actual` by-name and converting
  its value to the expected value's type.
- Have both curried forms delegate to the ordinary, dynamically dispatched
  `assertEquals` so the grading mixin can select the diagnostic behavior.
- Share conversion selection between these operations. Do not rely solely on
  a generic `into[A]` parameter: Scala 3.9.0 probes widened the inferred target
  type and skipped the conversion. Check inference, evaluation count, and
  rejection of unrelated types in the final API.
- Conversions are directional and do not automatically lift through lists or
  options. Preserve the TST tests' custom character-sequence/string comparison
  behavior, including their list and option cases, through suitable conversions
  or explicit normalization.
- Replace numeric `+-` checks with existing assertions. Rewrite compound
  Boolean checks (alternatives and implications) without retaining Scalactic's
  tolerance DSL.
- Port `assertSameElements`; replace `Assertion` results with `Unit`, including
  `Promise[Assertion]` uses. Replace `source.Position` with `munit.Location`
  where helpers should report the caller's location.
- Map `assertThrows` to `intercept`, preserve inspection of intercepted
  exceptions, and replace or support message-free `fail()` calls.
- Replace `assertCompiles` with compile-success checks, e.g. checking that
  MUnit's `compileErrors` returns an empty string on Scala 3.

### Diagnostics, suites, and grading

- Keep MUnit's default rich diagnostics and diffs in sample suites, including
  when equality uses an implicit conversion.
- In grading suites, bypass equality-failure diagnostics entirely. Override
  `assertEquals` in the grading mixin to call the supplied `Compare.isEqual`
  and, on inequality, report an ordinary `fail` with a short message. Keep
  equality/conversion semantics identical to those in sample suites, without
  entering MUnit's default comparison-reporting path or calling the operands'
  `toString` for diagnostics.
- Adding the grading mixin should switch diagnostic behavior without changing
  test bodies, replacing the current grading-prettifier arrangement. A custom
  printer or truncating an already-built string/diff is insufficient. Ensure
  standalone assertion helpers honor the selected diagnostic policy too.
- Keep grading arithmetic separate from framework execution and reporting.
  Support arbitrary nonnegative test and suite weights, nested weighted groups,
  and zero-weight tests that still run and report failures.
- Default test and suite weights to 1. Keep point-value tags such as `2.points`
  and `5.points` for explicit weights. Use typed MUnit tags on tests and support
  the same point tags as suite/group metadata in our grading layer if MUnit
  does not expose a suitable suite-tag API. A suite's weight applies to that
  suite in its parent group, independently of the weights of its tests.
- Preserve test registration through loops/helper methods, inherited tests,
  generic base suites, and grading subclasses.
- Replace `Suites`/`GradingSuites` aggregation and the standalone `Grade` runner.
  Accept explicitly constructed parameterized suite instances and distinguish
  their display names and results, including repeated instances of one class.
- Preserve suite-level setup and ordered grading execution where shared state
  requires it. Ensure grading integration does not override user `beforeAll`
  behavior or vice versa.
- Keep skipped tests out of grading. Preserve per-test assumptions and define
  suite-validation behavior for assumptions currently executed in constructors
  (notably checks for missing/incomplete test resources).
- Use the test suites in `Programs-761_861`, `Programs-761_861-new-setup`, and
  `Assignments-735_835` as migration examples and compatibility checks.
