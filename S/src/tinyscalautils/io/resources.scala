package tinyscalautils.io

import java.io.{ Closeable, IOException, InputStream }
import java.net.{ URI, URL }
import java.nio.file.{ Files, Path }
import java.util.MissingResourceException
import java.util.zip.{ Deflater, GZIPInputStream, GZIPOutputStream }
import scala.util.control.NonFatal

/** A read-only classpath resource, optionally backed by a fallback URI. Constructing a resource
  * captures the current thread's context class loader and performs no IO; each read opens it anew.
  * Names are relative to the classpath root and must not start with a slash. A null context class
  * loader selects the system class loader.
  *
  * @since 2.0
  */
final class Resource private[io] (name: String, fallback: Option[URI]):
   require(!name.startsWith("/"), "resource names are global and must not start with a slash")

   private val loader =
      Option(Thread.currentThread().getContextClassLoader)
         .getOrElse(ClassLoader.getSystemClassLoader)

   private def open(): InputStream =
      searchResource()
         .map(openResourceURL)
         .orElse(fallback.map(openFallback))
         .getOrElse(throw MissingResourceException("resource not found", "file", name))

   private def searchResource(): Option[URL] =
      def find(n: String) = Option(loader.getResource(n))
      if name.endsWith(".gz") then find(name)
      else find(name).orElse(find(name + ".gz"))

   private def openFallback(base: URI): InputStream =
      def open(n: String) = openResourceURL(base.resolve(n).toURL)
      if name.endsWith(".gz") then open(name)
      else
         try open(name + ".gz")
         catch case _: IOException => open(name)

object Resource:
   /** Reads UTF-8 text, decompressing gzip resources automatically. */
   given Input[Resource] = r => InputStreamIsInput.source(r.open())

/** A filesystem resource. Reads and writes use the exact path, decompressing or compressing data
  * when its filename ends with `.gz`. Text is UTF-8. Constructing a resource performs no IO;
  * existing files are replaced only when writing. Parent directories must already exist.
  *
  * @since 2.0
  */
final class FileResource private[io] (private val path: Path)

object FileResource:
   given Input[FileResource] = r => InputStreamIsInput.source(openResourceURL(r.path.toUri.toURL))

   given Output[FileResource] =
      r =>
         val stream = Files.newOutputStream(r.path)
         if r.path.toString.endsWith(".gz") then
            wrapResourceStream(stream): out =>
               new GZIPOutputStream(out):
                  `def`.setLevel(Deflater.BEST_COMPRESSION)
         else stream

/** Describes a classpath resource, capturing the current thread's context class loader. The name is
  * relative to the classpath root and must not start with a slash. Reading tries `name` followed by
  * `name.gz`, unless the name already ends in `.gz`, and decompresses gzip data. Missing resources
  * fail when read.
  *
  * @since 2.0
  */
def resource(name: String): Resource = new Resource(name, None)

/** Describes a classpath resource with an absolute fallback URI, capturing the current thread's
  * context class loader. The name is relative to the classpath root and must not start with a
  * slash. Reading first searches the classpath as above. If absent, the fallback is searched for
  * `name.gz` and then `name`. Explicit `.gz` names are tried only once. Gzip data is decompressed
  * automatically.
  *
  * @since 2.0
  */
def resource(fallback: URI)(name: String): Resource =
   require(fallback.isAbsolute, "fallback URI must be absolute")
   new Resource(name, Some(fallback))

/** Describes a filesystem resource for reading or writing. The `.gz` suffix selects gzip
  * decompression or best-level compression; other paths use plain data.
  *
  * @since 2.0
  */
def resource(path: Path): FileResource = new FileResource(path)

private def openResourceURL(url: URL): InputStream =
   val stream = url.openStream()
   if url.getPath.endsWith(".gz") then wrapResourceStream(stream)(GZIPInputStream(_)) else stream

// A gzip constructor can fail after the underlying file or URL stream has already been opened.
private def wrapResourceStream[A <: Closeable, B](stream: A)(wrap: A => B): B =
   try wrap(stream)
   catch
      case NonFatal(error) =>
         try stream.close()
         catch case NonFatal(closingError) => error.addSuppressed(closingError)
         throw error
