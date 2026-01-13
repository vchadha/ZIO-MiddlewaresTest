import zio.{Clock, Duration, Ref}
import zio.http.{Handler, Method, Middleware, Request, Response, Routes}
import zio.test.{Spec, TestClock, TestEnvironment, ZIOSpecDefault, assertTrue}

import java.util.concurrent.TimeUnit
import zio.Scope

object MiddlwaresSpec extends ZIOSpecDefault {

    override def spec: Spec[TestEnvironment & Scope, Any] = suite("MiddlewaresSpec")(
        suite("middleware concatenation")(
            // Test multiple middlewares follows zio docs: https://ziohttp.com/reference/aop/middleware/#attaching-multiple-middlewares
            // routes @@ (f1 ++ f2 ++ f3) => The f1 ++ f2 ++ f3 applies from left to right with f1 first followed by others, like this: f3(f2(f1(routes)))
            test("should follow ordering from zio docs using ++ operator") {
                for {
                    // List references to track middleware order and duration of middlewares
                    middlewareOrderRef <- Ref.make(List.empty[String])
                    middlewareDurationRef <- Ref.make(List.empty[(String, Long)])

                    // Create example middlewares
                    middleware1 = createOrderedTestMiddleware(name = "f1", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)
                    middleware2 = createOrderedTestMiddleware(name = "f2", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)
                    middleware3 = createOrderedTestMiddleware(name = "f3", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)

                    // Concat middlewares like docs describe
                    middlewares = middleware1 ++ middleware2 ++ middleware3

                    // Create app and process request
                    app = testRoutes @@ middlewares
                    testRequest = Request.get("/test")
                    _ <- app.runZIO(testRequest)

                    // Get final middleware order and middleware durations
                    finalMiddlewareOrder <- middlewareOrderRef.get
                    finalMiddlewareDurations <- middlewareDurationRef.get

                    // Expected middleware order and durations
                    expectedMiddlewareOrder = List(
                        "f3-start",
                        "f2-start",
                        "f1-start",
                        "f1-end",
                        "f2-end",
                        "f3-end"
                    )

                    expectedMiddlewareDurations = List(
                        ("f1-end", 1000L),
                        ("f2-end", 2000L),
                        ("f3-end", 3000L)
                    )
                } yield assertTrue(
                    // FAILS: Actually List("f1-start", "f2-start", "f3-start", "f3-end", "f2-end", "f1-end")
                    finalMiddlewareOrder == expectedMiddlewareOrder,
                    // FAILS: Actually List(("f3-end", 1000), ("f2-end", 2000), ("f1-end", 3000))
                    finalMiddlewareDurations == expectedMiddlewareDurations

                    // Question: Does the above imply routes @@ (f1 ++ f2 ++ f3) => f1(f2(f3(routes))) or am I parsing the docs wrong?
                )
            },

            test("should follow ordering from zio docs using @@ operator") {
                for {
                    // List references to track middleware order and duration of middlewares
                    middlewareOrderRef <- Ref.make(List.empty[String])
                    middlewareDurationRef <- Ref.make(List.empty[(String, Long)])

                    // Create example middlewares
                    middleware1 = createOrderedTestMiddleware(name = "f1", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)
                    middleware2 = createOrderedTestMiddleware(name = "f2", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)
                    middleware3 = createOrderedTestMiddleware(name = "f3", middlewareOrderRef = middlewareOrderRef, middlewareDurationRef = middlewareDurationRef)

                    // Create app and process request with multiple middlewares
                    app = testRoutes @@ middleware1 @@ middleware2 @@ middleware3
                    testRequest = Request.get("/test")
                    _ <- app.runZIO(testRequest)

                    // Get final middleware order and middleware durations
                    finalMiddlewareOrder <- middlewareOrderRef.get
                    finalMiddlewareDurations <- middlewareDurationRef.get

                    // Expected middleware order and durations
                    expectedMiddlewareOrder = List(
                        "f3-start",
                        "f2-start",
                        "f1-start",
                        "f1-end",
                        "f2-end",
                        "f3-end"
                    )

                    expectedMiddlewareDurations = List(
                        ("f1-end", 1000L),
                        ("f2-end", 2000L),
                        ("f3-end", 3000L)
                    )
                } yield assertTrue(
                    // This test PASSES
                    finalMiddlewareOrder == expectedMiddlewareOrder,
                    finalMiddlewareDurations == expectedMiddlewareDurations
                )
            }
        )
    )

    /**
      * Create a sample test route that responds with a 200 OK status.
      */
    private val testRoutes: Routes[Any, Nothing] =
        Routes(
            Method.GET / "test" -> Handler.ok
        )

    /**
      * Create a test middleware that tracks execution order and duration of middlewares.
      * It appends a header with the name "X-Middleware-{name}" and value "applied" to the
      * response and updates the reference lists.
      *
      * @param name Name of the middleware
      * @param middlewareOrderRef Reference list that tracks execution order
      * @param middlewareDurationRef Reference list that tracks duration
      * @return Middleware object
      */
    private def createOrderedTestMiddleware(
        name: String,
        middlewareOrderRef: Ref[List[String]],
        middlewareDurationRef: Ref[List[(String, Long)]]
    ): Middleware[Any] =
        new Middleware[Any] {
            override def apply[R, E](routes: Routes[R, E]): Routes[R, E] = 
                routes.transform[R] { http =>
                    Handler.scoped[R] {
                        Handler.fromFunctionZIO { (request: Request) =>
                            for {
                                // Get start time, adjust clock, update order reference
                                startTime <- Clock.currentTime(TimeUnit.MILLISECONDS)
                                _ <- TestClock.adjust(Duration.fromSeconds(1))
                                _ <- middlewareOrderRef.update(_ :+ name + "-start")

                                // Execute request
                                response <- http(request)

                                // Get end time, update order reference, update duration reference
                                endTime <- Clock.currentTime(TimeUnit.MILLISECONDS)
                                _ <- middlewareOrderRef.update(_ :+ name + "-end")
                                _ <- middlewareDurationRef.update(_ :+ (name + "-end", endTime - startTime))
                            } yield response.addHeader(s"X-Middleware-$name", "applied")
                        }
                    }
                }
        }
}
