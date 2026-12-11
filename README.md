# SocketBasics

A Java socket programming project built from scratch to learn TCP sockets, blocking I/O, and concurrency — culminating in a multi-client chat server. No external chat/networking libraries; just `java.net` and `java.util.concurrent`.

## Stack

- Java 17
- `ServerSocket` / `Socket` (blocking I/O)
- `java.util.concurrent` (`Thread`, `ExecutorService`)
- `java.util.regex` (`Pattern`, `Matcher`)

## Versions

### v0.1 — Single client echo
- `ServerSocket` accepts one connection, reads a single line via `BufferedReader`, connection closes.
- Established the basic handshake and confirmed `accept()` blocks until a client connects.

### v0.2 — Fixed-count multi-client
- Accept loop handled a hardcoded number of clients sequentially.
- Surfaced the core limitation: one client being processed blocks all others from being accepted/handled — confirmed live with a deliberate `Thread.sleep(5000)` after `accept()`.

### v0.3 — Unbounded accept loop
- Replaced the fixed count with `while (true)` around `accept()`.
- Two-way messaging working: `Client` writes via `PrintWriter`, server reads via `BufferedReader` wrapping `InputStreamReader` wrapping the socket's `InputStream`.

### v0.4 — Thread-per-client
- Client handling extracted into `processClient(Socket)`, kept deliberately unaware of threading (separation of concerns) so the threading model could change later without touching this method.
- Accept loop spawns a raw `Thread` per connection.
- Resolved checked-exception propagation out of a `Runnable` lambda by moving `try/catch` inside `processClient` and adopting try-with-resources for the socket and stream chain — eliminated manual `close()` handling and unchecked-exception wrapping entirely.
- Verified with concurrent test clients (staggered connects) — no dropped or blocked connections.

### v0.5 — Persistent per-client read loop
- `processClient` now loops on `readLine()` instead of reading once, so a client can send multiple messages over one connection.
- Distinguishes graceful disconnect (`readLine()` returns `null` on end-of-stream) from abrupt disconnect (`IOException`).
- Verified with multiple clients each sending multiple sequential messages.

### v0.6 — Fixed thread pool
- Swapping raw `Thread`-per-client for `Executors.newFixedThreadPool(4)`, capping concurrent client capacity intentionally rather than unboundedly.
- Known tradeoff: since `processClient` blocks for the full duration of a connection, pool size directly caps concurrent connections — a 5th client queues until a slot frees up. This is treated as an intentional "room capacity" constraint for the group chat use case, not a bug.

### v0.7 — Group chat
- Added a shared `ConcurrentHashMap<String, PrintWriter>` registry of connected clients on the `Server`, keyed initially by a per-connection id, with broadcast on message receipt (loop the map, skip the sender).
- Split `Client` responsibilities: a spawned read thread processes messages broadcast by the server, while the main thread handles user input/writes — so reading and writing never block each other.
- Fixed self-echo in the broadcast loop and a cleanup bug where disconnect cleanup only ran on the graceful path, not on exception — moved into a `finally` block so it runs either way.
- Tested end-to-end with 3 concurrent real client processes; broadcast correctly excludes sender, clean disconnects don't affect other clients.

### v0.8 — Client identifiers (usernames)
- Registry key changed from connection id to username (`ConcurrentHashMap<String, PrintWriter>`); first line a client sends after connecting is always treated as the username.
- Duplicate usernames rejected via `putIfAbsent` (atomic check-and-insert, closes the check-then-act race a `containsKey` + `put` pair would have) with a retry loop asking the client to try again rather than disconnecting them.
- Added regex-based format validation (`Pattern.compile("^(?=.*[a-zA-Z])[a-zA-Z0-9_]+$")`) — must contain a letter, alphanumeric + underscore only. Usernames are lowercased before use as the registry key.
- Found and fixed a real concurrency bug: an early version held `Matcher` as a shared field, mutated concurrently by every client thread — corrected to keep `Matcher` local per validation call, while `Pattern` stays a shared field since it's immutable and safe to reuse. Shared-nothing concurrency for the stateful part, shared immutable state for the rest.

### v0.9 — Disconnect cleanup
- Cleanup on disconnect handled in a `finally` block, removing the client's username key from the registry regardless of graceful (`readLine()` returns `null`) or abrupt (`IOException`) exit — so the server never writes to a dead socket.

## Planned

- **v1.0 — Private messaging**: direct lookup and write to a single client's writer via the registry.
- **Future**: revisit the blocking-I/O thread-per-connection ceiling — options include Java NIO (`Selector`-based non-blocking I/O) or virtual threads (Project Loom, Java 21+) to decouple thread count from concurrent connection count.

## Notes

Built incrementally, one concept at a time, without copying code — each version above was reached by hitting a real limitation of the previous one first (blocking accept, checked exceptions in lambdas, single-message connections, unbounded thread growth, shared mutable state across threads) and fixing it deliberately.