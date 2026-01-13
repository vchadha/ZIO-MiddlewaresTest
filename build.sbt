val V = new {
    val scalaVersion = "3.3.7"
    val zio = "2.1.24"
    val zioHttp = "3.7.4"
}

ThisBuild / version := "0.1.0-SNAPSHOT"

ThisBuild / scalaVersion := V.scalaVersion

lazy val root = (project in file("."))
    .settings(
        name := "zio-middlewares-test",
        libraryDependencies ++= Seq(
            "dev.zio" %% "zio" % V.zio,
            "dev.zio" %% "zio-http" % V.zioHttp,
            "dev.zio" %% "zio-test" % V.zio % Test,
            "dev.zio" %% "zio-test-sbt" % V.zio % Test
        ),
        testFrameworks += new TestFramework("zio.test.sbt.ZTestFramework")
    )
