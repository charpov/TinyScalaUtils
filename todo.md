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

## Conversion-aware equality helpers

- Design ScalaTest equality helpers that apply user-defined implicit conversions while preserving
  ordinary comparisons when the operand types already conform.
- Consider `assertEquals(actual, expected)`, `assertEquals(actual)(expected)`, and
  `assertResult(expected)(actual)`. Keep conversion direction explicit: convert the expected value
  to the actual type in actual-first forms, and the actual value to the expected type in the
  expected-first form.
- Verify type inference, conversion precedence, single evaluation, caller locations, and the
  explicitly selected Scalactic prettifier. A generic `into[A]` parameter alone widened inferred
  target types and skipped conversions in Scala 3.9.0 probes.
- Conversions do not automatically lift through lists or options. Account for coursework cases
  involving custom character sequences, strings, and collections without accepting unrelated types.
