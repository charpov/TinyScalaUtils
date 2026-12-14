#!/usr/bin/env python3
"""Stage and run migrated coursework without changing its original checkout.

Run ./mill T.compile first. This migration is specific to Programs-761_861-new-setup;
the generated sources and logs are retained in the printed temporary directory.
"""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]


def mill_value(name):
    return json.loads((ROOT / "out/T" / (name + ".json")).read_text())["value"]


def resolve(ref):
    path = ref.split(":")[-1]
    for key, value in {
        "$WORKSPACE": ROOT, "$MILL_OUT": ROOT / "out", "$HOME": Path.home(),
        "$COURSIER": Path.home() / "Library/Caches/Coursier/v1",
    }.items():
        path = path.replace(key, str(value))
    return path


def consumer_ref(ref):
    # The library is built with 3.9; the coursework compiler and runtime use 3.10.1.
    return ref.replace('/3.9.0/', '/3.10.1/').replace('-3.9.0.jar', '-3.10.1.jar')


def split_args(text):
    """Split on commas outside strings and nested delimiters."""
    return [text[a:b].strip() for a, b in boundaries(text)]


def boundaries(text):
    start = depth = i = 0
    while i < len(text):
        if text[i:i+3] == '"""':
            i = text.index('"""', i + 3) + 3
            while i < len(text) and text[i] == '"':
                i += 1
            continue
        if text[i] == '"':
            i += 1
            while i < len(text):
                if text[i] == '\\':
                    i += 2
                elif text[i] == '"':
                    i += 1
                    break
                else:
                    i += 1
            continue
        if text[i] in "([{":
            depth += 1
        elif text[i] in ")]}":
            depth -= 1
        if text[i] == ',' and depth == 0:
            yield start, i
            start = i + 1
        i += 1
    yield start, len(text)


def calls(text, name, rewrite):
    # Rewrite balanced calls, scanning through strings and nested parentheses.
    pattern = re.compile(r"\b" + name + r"\(")
    pos = 0
    while match := pattern.search(text, pos):
        begin = match.end()
        # A synthetic outer argument lets the same tokenizer find the close.
        tail = text[begin:]
        depth = 1
        quoted = False
        i = 0
        while i < len(tail):
            if tail[i:i+3] == '"""' and not quoted:
                i = tail.index('"""', i+3) + 3
                while i < len(tail) and tail[i] == '"':
                    i += 1
                continue
            c = tail[i]
            if quoted and c == '\\':
                i += 2
                continue
            if c == '"':
                quoted = not quoted
            elif not quoted:
                depth += (c == '(') - (c == ')')
                if depth == 0:
                    break
            i += 1
        replacement = rewrite(tail[:i])
        if replacement is None:
            pos = begin
        else:
            text = text[:match.start()] + replacement + tail[i+1:]
            pos = match.start() + len(replacement)
    return text


def migrate(text):
    # Mastermind deliberately checks its opaque Int representations.
    if 'lazy val p1335BBW' in text:
        for value in ['BBW', 'p1335', 'p1335BBW']:
            text = text.replace(f'assert({value} ===', f'assert({value}.asInstanceOf[Int] ===')
        text = text.replace('Seq.fill(50)(randomScore()))', 'Seq.fill(50)(randomScore()).map(_.asInstanceOf[Int]))')
        text = text.replace('Seq.fill(50)(randomPattern()(0)))', 'Seq.fill(50)(randomPattern()(0)).map(_.asInstanceOf[Int]))')
        text = text.replace('Seq.fill(50)(randomPattern()(0).scored(randomScore())))', 'Seq.fill(50)(randomPattern()(0).scored(randomScore())).map(_.asInstanceOf[Int]))')
    text = re.sub(r"^import .*?(?:org\.scalatest|org\.scalactic|assertExpr|DualTimeLimits|tagobjects\.when|test\.tags\.Async|tagobjects\.Async|Points\.point).*$\n?", "", text, flags=re.M)
    text = re.sub(r"^@Async\s*\n", "", text, flags=re.M)
    text = re.sub(r"^\s*self: (?:org\.scalatest\.)?TestSuite =>\s*\n", "\n", text, flags=re.M)
    text = text.replace("AnyFunSuite", "munit.FunSuite with evaluation.Support")
    text = text.replace(" with Tolerance", "").replace("extends DualTimeLimits", "extends evaluation.Support")
    text = text.replace("assertThrows[", "intercept[").replace("assertExpr(", "assertEquals(")
    text = text.replace("fail()", 'fail("failed")')
    text = re.sub(r"\.(?:point|pt)\b", ".points", text)
    text = re.sub(r"\bSlow\b", "slow", text)
    text = text.replace("Async, ", "").replace(", Async", "")

    def assertion(expr):
        # All standalone equalities use assertEquals, so grading never formats values.
        if '===' not in expr:
            return None
        if any(op in expr for op in [' || ', ' && ']):
            return 'assert(' + expr.replace('===', '==') + ')'
        actual, expected = expr.split('===', 1)
        # ScalaTest compares nested arrays structurally; MUnit deliberately does not.
        if actual.strip().startswith(('makeMagicSquare(', 'parse(printMagicSquare(')):
            actual = f'{actual.strip()}.iterator.map(_.toSeq).toSeq'
            expected = f'{expected.strip()}.iterator.map(_.toSeq).toSeq'
        if '+-' in expected:
            expected, epsilon = expected.split('+-', 1)
            return f'assertEqualsDouble({actual.strip()}, {expected.strip()}, {epsilon.strip()})'
        return f'assertEquals({actual.strip()}, {expected.strip()})'

    text = calls(text, 'assert', assertion).replace('===', '==')
    text = calls(text, 'assertCompiles', lambda expr: f'assertEquals(compileErrors({expr}), "")')

    def test_args(expr):
        args = split_args(expr)
        name, *tags = args
        # Move legacy point annotations out of display names and into native tags.
        if weight := re.search(r'\[(\d+(?:\.\d+)?)\s*(?:pt|pts|points?)\]', name):
            tags.append(weight[1] + '.points')
        if not tags:
            return None
        return 'test(' + name + ''.join(f'.tag({t})' for t in tags) + ')'

    text = calls(text, 'test', test_args)
    text = re.sub(r"override val (short|long)TimeLimit\s*=\s*(\d+)\.(seconds|minutes)",
                  lambda m: ('override def defaultTimeout: Double = ' if m[1] == 'short' else 'override def slow: munit.Tag = Timeout(')
                  + str(int(m[2]) * (60 if m[3] == 'minutes' else 1))
                  + ('' if m[1] == 'short' else ')'), text)
    # Put suite weights in metadata; class bodies in this checkout use indentation.
    chunks = re.split(r"(?=^class |^trait |^object )", text, flags=re.M)
    for i, chunk in enumerate(chunks):
        weight = re.search(r"Grading(?:Suites)?\((\d+)\)", chunk)
        if not weight:
            continue
        value = weight[1]
        chunk = re.sub(r"GradingSuites\(\d+\)\(", "GradingSuites(", chunk)
        chunk = re.sub(r"Grading\(\d+\)", "Grading", chunk)
        # The definition header ends at its first colon or at its final parenthesis.
        header, *body = chunk.rstrip().split(':\n', 1)
        chunks[i] = header + ':\n   override def tags: Set[munit.Tag] = Set(' + value + '.points)\n' + (body[0] if body else '') + '\n\n'
    text = ''.join(chunks)
    # Imports after package also cover suites with no previous Tiny imports.
    return re.sub(r"(^package [^\n]+\n)", r"\1\nimport tinyscalautils.test.tagobjects.{Timeout, NoTimeout}\nimport tinyscalautils.test.tagobjects.Points.*\nimport tinyscalautils.test.assertions.given\nimport evaluation.when\n", text, count=1, flags=re.M)


SUPPORT = '''package evaluation
import munit.Tag
import tinyscalautils.test.tagobjects.Timeout
trait Support extends tinyscalautils.test.assertions.Assertions:
   def slow: Tag = Timeout(60)
extension (tag: Tag)
   def when(condition: Boolean): Tag = if condition then tag else Tag("ordinary")
'''


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("projects", nargs="*", help="Project names, e.g. Dummy Polynomials")
    parser.add_argument("--source", type=Path, default=Path.home() / "GIT/Programs-761_861-new-setup")
    parser.add_argument("--deadline", type=int, default=600, help="Seconds allowed per coursework grading run")
    parser.add_argument("--compile-only", action="store_true")
    parser.add_argument("--skip-marathon", action="store_true", help="Ignore Mastermind's explicit 30-minute test")
    args = parser.parse_args()
    stage = Path(tempfile.mkdtemp(prefix="tiny-2-coursework-"))
    print(f"Staged coursework: {stage}", flush=True)
    compiler_refs = None
    for file in sorted((args.source / 'out').rglob('scalaCompilerClasspath.json')):
        refs = json.loads(file.read_text())['value']
        if any('/scala3-compiler_3/3.10.1/' in ref for ref in refs):
            compiler_refs = refs
            break
    if compiler_refs is None:
        parser.error('Resolve Scala 3.10.1 in the coursework checkout first')
    compiler = list(map(resolve, compiler_refs))
    dependencies = [resolve(consumer_ref(ref)) for ref in mill_value("compileClasspath")]
    for path in compiler + dependencies:
        if path.endswith('.jar') and not Path(path).is_file():
            parser.error(f'Missing consumer dependency: {path}; resolve Scala 3.10.1 in the coursework checkout first')
    compiler_cp = os.pathsep.join(compiler)
    cp = os.pathsep.join([*dependencies, str(ROOT / 'out/T/compile.dest/classes')])
    java = str(Path(resolve(mill_value("javaHome"))) / "bin/java")
    projects = sorted(args.source.glob("[0-6]/*/test-instructor/src"))
    status = 0
    for src in projects:
        project = src.parents[1]
        if args.projects and project.name not in args.projects:
            continue
        dest = stage / project.name
        files = []
        for folder in ['src', 'src-instructor', 'test-instructor/src']:
            for path in (project / folder).rglob('*.scala'):
                text = path.read_text()
                if path.name == 'prettifier.scala' or 'extends org.scalatest.Suites' in text:
                    continue
                if folder == 'test-instructor/src':
                    text = migrate(text)
                    if args.skip_marathon:
                        text = text.replace('.tag(Timeout(30 * 60))', '.ignore')
                target = dest / path.relative_to(project)
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(text)
                files.append(str(target))
        support = dest / 'Support.scala'
        support.write_text(SUPPORT)
        package = re.search(r'^package (\w+)', (src / f'program{project.parent.name}/GradingTests.scala').read_text(), re.M)[1]
        runner = dest / 'Evaluate.scala'
        runner.write_text(f'''object Evaluate:
   def main(args: Array[String]): Unit =
      val report = tinyscalautils.test.grading.Grader.run(new {package}.GradingTests, output = println)
      println(s"RESULT ${{report.score}} fraction=${{report.score.fraction}}")
      System.exit(if report.score.successful then 0 else 1)
''')
        classes = dest / 'classes'
        classes.mkdir()
        command = [java, '-Xmx2g', '-cp', compiler_cp, 'dotty.tools.dotc.Main', '-color:never', '-classpath', cp,
                   '-java-output-version:17', '-source:future', '-language:implicitConversions',
                   '-Yimports:java.lang,scala,scala.Predef,tinyscalautils.assertions', '-d', str(classes),
                   *files, str(support), str(runner)]
        with (dest / 'compile.log').open('w') as log:
            compiled = subprocess.run(command, stdout=log, stderr=subprocess.STDOUT)
        if compiled.returncode:
            print(f'{project.name}: COMPILE FAILED ({dest}/compile.log)', flush=True)
            status = 1
            continue
        if args.compile_only:
            print(f'{project.name}: compiled', flush=True)
            continue
        resources = [str(project / p) for p in ['resources', 'resources-instructor', 'test-instructor/resources']]
        start = time.monotonic()
        with (dest / 'run.log').open('w') as log:
            try:
                result = subprocess.run([java, '-Xmx4g', '-Xss64m', '-cp', os.pathsep.join([str(classes), cp, *resources]), 'Evaluate'],
                                        cwd=dest, stdout=log, stderr=subprocess.STDOUT, timeout=args.deadline)
                status |= bool(result.returncode)
            except subprocess.TimeoutExpired:
                status = 1
                print(f'{project.name}: RUN EXCEEDED {args.deadline}s', flush=True)
                continue
        print(f'{project.name}: {time.monotonic() - start:.1f}s { (dest / "run.log").read_text().strip()[-1000:] }', flush=True)
    raise SystemExit(status)


if __name__ == '__main__':
    main()
