package tinyscalautils.io

import org.scalatest.funsuite.AnyFunSuite

import java.nio.file.{ AccessDeniedException, Files, Path, Paths }
import java.util

class FilesSuite extends AnyFunSuite:
   val dir     = Paths.get(getClass.getResource("/foo.txt").toURI).getParent
   val files   = Set("foo.txt", "bar.txt", "nums.txt", "ok1.txt", "ok2.txt.gz")
   val subdirs = Set("tinyscalautils")

   test("listPaths"):
      assert(listPaths(dir).map(_.getFileName.toString).toSet == files ++ subdirs)

   test("readPaths, array factory"):
      val result: Array[Path] = readPaths(Array)(dir)
      assert(result.iterator.map(_.getFileName.toString).toSet == files ++ subdirs)
      val file = dir.resolve("foo.txt")
      assertThrows[IllegalArgumentException](readPaths(Array)(file))
      assert(readPaths(Array)(file, silent = true).isEmpty)

   test("listPaths, errors"):
      // Other suites read classpath resources concurrently; don't change their permissions.
      val restricted = Files.createTempDirectory("tiny-restricted")
      val perms = Files.getPosixFilePermissions(restricted)
      try
         Files.setPosixFilePermissions(restricted, util.Collections.emptySet)
         assertThrows[AccessDeniedException](listPaths(restricted))
         assert(listPaths(restricted, silent = true).isEmpty)
      finally
         Files.setPosixFilePermissions(restricted, perms)
         Files.delete(restricted)

   test("listPaths, argument"):
      assertThrows[IllegalArgumentException](listPaths(dir.resolve("foo.txt")))
