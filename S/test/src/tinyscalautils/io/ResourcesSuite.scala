package tinyscalautils.io

import org.scalatest.funsuite.AnyFunSuite

import java.io.IOException
import java.net.{ URI, URLClassLoader }
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{ Files, Path }
import java.util.MissingResourceException
import java.util.zip.{ GZIPInputStream, GZIPOutputStream }
import scala.util.Using

class ResourcesSuite extends AnyFunSuite:
   private def temporaryDirectory[A](body: Path => A): A =
      val dir = Files.createTempDirectory("tiny-resources")
      try body(dir)
      finally
         Using.resource(Files.list(dir))(_.forEach(p => { Files.delete(p); () }))
         Files.delete(dir)

   private def withContextClassLoader[A](loader: ClassLoader)(body: => A): A =
      val thread   = Thread.currentThread()
      val previous = thread.getContextClassLoader
      thread.setContextClassLoader(loader)
      try body
      finally thread.setContextClassLoader(previous)

   // Independent gzip helpers ensure resource readers and writers don't merely share a bug.
   private def gzip(path: Path, text: String): Unit =
      Using.resource(new GZIPOutputStream(Files.newOutputStream(path)))(_.write(text.getBytes(UTF_8)))

   private def gunzip(path: Path): String =
      Using.resource(new GZIPInputStream(Files.newInputStream(path))): stream =>
         new String(stream.readAllBytes(), UTF_8)

   test("classpath names are relative to the classpath root"):
      assert(read(resource("ok1.txt")) == "ok\n")
      assert(read(resource("tinyscalautils/io/rel.txt")) == "line1\nline2\n")
      assert(readAllInto(Vector)(resource("tinyscalautils/io/rel.txt")) == Vector("line1", "line2"))
      Using.resource(readingAll(resource("tinyscalautils/io/rel.txt"))): lines =>
         assert(lines.toList == List("line1", "line2"))
      assertThrows[MissingResourceException](read(resource("rel.txt")))

   test("classpath resource names must not start with a slash"):
      assertThrows[IllegalArgumentException](resource("/ok1.txt"))
      assertThrows[IllegalArgumentException](resource(URI.create("file:/unused/"))("/ok1.txt"))

   test("resources capture the context class loader when constructed"):
      temporaryDirectory: first =>
         temporaryDirectory: second =>
            Files.writeString(first.resolve("context.txt"), "first")
            Files.writeString(second.resolve("context.txt"), "second")
            Using.resource(new URLClassLoader(Array(first.toUri.toURL), null)): firstLoader =>
               Using.resource(new URLClassLoader(Array(second.toUri.toURL), null)): secondLoader =>
                  val (input, withFallback) = withContextClassLoader(firstLoader):
                     (resource("context.txt"), resource(second.toUri)("context.txt"))
                  withContextClassLoader(secondLoader):
                     assert(read(input) == "first")
                     assert(read(withFallback) == "first")
                     assert(read(resource("context.txt")) == "second")
                     Files.writeString(first.resolve("context.txt"), "updated")
                     assert(read(input) == "updated")

   test("a null context class loader uses the system class loader"):
      val input = withContextClassLoader(null)(resource("java/lang/Object.class"))
      Using.resource(input.source)(_ => ())

   test("implicit and explicit gzip classpath resources"):
      assert(read(resource("ok2.txt")) == "ok\n")
      assert(read(resource("ok2.txt.gz")) == "ok\n")

   test("missing classpath resources are lazy and support silent reads"):
      val missing = resource("missing-resource.txt")
      assertThrows[MissingResourceException](read(missing))
      assert(read(missing, silent = true) == "")

   test("classpath resources take precedence over fallback files"):
      temporaryDirectory: dir =>
         gzip(dir.resolve("ok1.txt.gz"), "fallback")
         gzip(dir.resolve("ok2.txt.gz"), "fallback")
         assert(read(resource(dir.toUri)("ok1.txt")) == "ok\n")
         assert(read(resource(dir.toUri)("ok2.txt")) == "ok\n")

   test("fallback prefers gzip and accepts plain files"):
      temporaryDirectory: dir =>
         Files.writeString(dir.resolve("fallback.txt"), "plain")
         val fallback = resource(dir.toUri)("fallback.txt")
         assert(read(fallback) == "plain")
         gzip(dir.resolve("fallback.txt.gz"), "compressed")
         assert(read(fallback) == "compressed")
         assert(read(resource(dir.toUri)("fallback.txt.gz")) == "compressed")

   test("fallback lookup is lazy and explicit gzip names don't get another suffix"):
      temporaryDirectory: dir =>
         val missing = resource(dir.toUri)("missing.txt")
         assertThrows[IOException](read(missing))
         Files.writeString(dir.resolve("missing.txt"), "created later")
         assert(read(missing) == "created later")
         gzip(dir.resolve("only.gz.gz"), "wrong name")
         assertThrows[IOException](read(resource(dir.toUri)("only.gz")))

   test("fallback must be absolute"):
      assertThrows[IllegalArgumentException](resource(URI.create("relative/"))("x"))

   test("filesystem descriptions are lazy and plain output is UTF-8"):
      temporaryDirectory: dir =>
         val path = dir.resolve("plain.txt")
         val file = resource(path)
         assert(!Files.exists(path))
         val text = "café — λ 日本語\n"
         write(file)(text)
         assert(Files.readString(path, UTF_8) == text)
         assert(read(file) == text)
         write(file, newline = true)("replacement")
         assert(read(file) == "replacement\n")

   test("gzip output interoperates with Java and reads independently written gzip"):
      temporaryDirectory: dir =>
         val path = dir.resolve("text.txt.gz")
         val file = resource(path)
         val text = "café — λ 日本語\n" * 100
         write(file)(text)
         assert(Files.readAllBytes(path).take(2).toSeq == Seq(0x1f.toByte, 0x8b.toByte))
         assert(gunzip(path) == text)
         assert(read(file) == text)
         gzip(path, "independent")
         assert(read(file) == "independent")
         write(file)("")
         assert(gunzip(path) == "")

   test("writeAll formatting and lazy input work for plain and gzip resources"):
      temporaryDirectory: dir =>
         for suffix <- Seq(".txt", ".txt.gz") do
            val path = dir.resolve("lines" + suffix)
            val file = resource(path)
            writeAll(file)(Iterator("α", "β"))
            assert(read(file) == "α\nβ\n")
            assert(readAllInto(Vector)(file) == Vector("α", "β"))
            Using.resource(readingAll(file)): lines =>
               assert(lines.toList == List("α", "β"))
            writeAll(pre = "[", sep = ",", post = "]")(file)(List(1, 2))
            assert(read(file) == "[1,2]")
            writeAll(file)(List.empty[String])
            assert(read(file) == "")
            if suffix.endsWith(".gz") then assert(gunzip(path) == "")

   test("filesystem reads use exact paths and report corrupt gzip"):
      temporaryDirectory: dir =>
         gzip(dir.resolve("missing.txt.gz"), "compressed")
         assertThrows[IOException](read(resource(dir.resolve("missing.txt"))))
         val path = dir.resolve("corrupt.gz")
         Files.writeString(path, "not gzip")
         assertThrows[IOException](read(resource(path)))
         assert(read(resource(path), silent = true) == "")

   test("ordinary IO keeps its existing filename semantics"):
      temporaryDirectory: dir =>
         val path = dir.resolve("ordinary.gz")
         write(path)("plain despite suffix")
         assert(read(path) == "plain despite suffix")

   test("gzip output is finalized when iteration fails"):
      temporaryDirectory: dir =>
         val path = dir.resolve("partial.gz")
         val values = new Iterator[String]:
            private var first = true
            def hasNext = true
            def next(): String =
               if first then
                  first = false
                  "written"
               else throw IllegalStateException("failed generator")
         intercept[IllegalStateException](writeAll(resource(path))(values))
         assert(gunzip(path).startsWith("written"))

   test("resource capabilities are supplied by companion typeclass instances"):
      summon[Input[Resource]]
      summon[Input[FileResource]]
      summon[Output[FileResource]]
      assertDoesNotCompile("summon[tinyscalautils.io.Output[tinyscalautils.io.Resource]]")
      assertDoesNotCompile("tinyscalautils.io.write(resource(\"ok1.txt\"))(\"overwrite\")")
