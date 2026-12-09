# Change Log

Each pull request adds its change under **Unreleased**, in the Added, Changed or Fixed list. Releasing renames that heading to the version; see RELEASING.md.

## [Unreleased]
[Unreleased]: https://github.com/abappi19/kmp-query/commits/main

### Changed
- 2.0.0 is a rewrite. The API now follows TanStack Query: same concepts, same option names, same defaults. It breaks 1.x; see "Migrating from 1.x" in the README.
- Kotlin 2.4.10, AGP 9.1.1, Compose Multiplatform 1.11.1. Apps should use Kotlin 2.4 or newer.
- `explicitApi()` and committed ABI dumps
- A sample app for Android, iOS, desktop and web in `sample/`
- `./check.sh` runs every check locally. CI runs on pull requests only, on Ubuntu.
- The version is `VERSION_NAME` in `gradle.properties`, and the release workflow checks the tag matches it.

### Added
- Artifacts
  - `io.github.abappi19:kmp-query:2.0.0`: the core, with no Compose dependency (Android, JVM, iOS, wasmJs, linuxX64)
  - `io.github.abappi19:kmp-query-compose:2.0.0`: Compose bindings, includes the core (Android, JVM, iOS, wasmJs)
- Queries
  - `QueryClient` with one shared cache entry and one in-flight request per key
  - `QueryState` with `status` and `fetchStatus`, kept separate as in TanStack
  - `staleTime`, `gcTime`, `retry` with backoff, `shouldRetry`, `enabled`, `initialData`, `placeholderData` / `keepPreviousData`, `refetchInterval`, `networkMode`, structural sharing
  - Infinite queries with `fetchNextPage`, `fetchPreviousPage` and `maxPages`
  - `KeyGroup` for typed query keys the IDE can suggest (`queryKeys.posts.detail(3)`)
- Client
  - `invalidateQueries`, `refetchQueries`, `cancelQueries` (aborts the request), `resetQueries`, `removeQueries`
  - `getQueryData`, `setQueryData`, `getQueriesData`, `setQueriesData`, `getQueryState`
  - `fetchQuery`, `prefetchQuery`, `isFetching` / `isFetchingFlow`, `isMutating` / `isMutatingFlow`
  - Query and mutation defaults by key prefix
- Mutations
  - `onMutate`, `onSuccess`, `onError` and `onSettled` with a context for optimistic updates and rollback
  - `mutationKey`, `retry`, `scope` (runs in order), `mutateAsync`
- Persistence
  - Implement `QueryPersistor` over any storage library, then opt in per query with `persist<T>()`. Supports `buster` and `maxAge`.
- Compose
  - `QueryClientProvider` (refetches stale queries on resume and on reconnect) and `LocalQueryClient`
  - `rememberQuery`, `rememberMutation`, `rememberInfiniteQuery`, `rememberIsFetching`, `rememberIsMutating`

### Fixed
- Nothing yet.

Not included yet: global cache callbacks, `failureCount` and the other extra state fields, `select`, `ensureQueryData`, and per-query refetch flags.


## [1.0.0]

First release: `createQuery` with four cache modes and `rememberCreateQuery`.
