# ZIO-MiddlewaresTest
Testing ordering of middlewares in ZIO

## Background
In ZIO, we can construct middlewares which can encapsulate/wrap requests before and after they are handled by the main application logic.
Further, we can concatenate middlewares producing a chain of wrappers around the original request object.

This test file is to provide understanding into the chaining of these middleware objects.

## Question

The [zio docs](https://ziohttp.com/reference/aop/middleware/#attaching-multiple-middlewares) state that chaining middlewares works as follows:

```
routes @@ (f1 ++ f2 ++ f3)
```

"The `f1 ++ f2 ++ f3` applies from left to right with f1 first followed by others, like this: `f3(f2(f1(routes)))`"

1. What does `f3(f2(f1(routes)))` mean? Is it:
- Order: when a new request comes in, it will first go through the `f3`'s incoming handler, then `f2`, then `f1`, and finally the routes, when the response is going out, it will go through the `f1`'s outgoing handler, then `f2`, then `f3`, and finally will be sent out?
- Duration: will `f1` have the shortest duration as it is the inner middleware?

2. Is `f1 ++ f2` the same as `f1 @@ f2`?

## Answer
From the test file we infer the following:

### For operator ++
`f1 ++ f2 ++ f3` gives us:
- Order: `f1( f2( f3( routes ) ) )`
- Duration: `f3` is the shortest duration, followed by `f2` then `f1` which is the longest

E.g. it is the opposite of what we hypothesised above.

### For operator @@
`f1 @@ f2 @@ f3` gives us:
- Order: `f3( f2( f1( routes ) ) )`
- Duration: `f1` is the shortest duration, followed by `f2` then `f3` which is the longest

This follows what the zio docs explicitly say about the `@@` operator.
