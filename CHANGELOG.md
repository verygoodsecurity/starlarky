# Changelog

## [1.4.1](https://github.com/verygoodsecurity/starlarky/compare/v1.4.0...v1.4.1) (2026-12-07)


### Bug Fixes

* HTTP headers read a name as its field value; json.dumps encodes headers ([#920](https://github.com/verygoodsecurity/starlarky/issues/920)) ([f34c726](https://github.com/verygoodsecurity/starlarky/commit/f34c72604453affb5ee49803b5a8d5247bc4c324))

## [1.4.0](https://github.com/verygoodsecurity/starlarky/compare/v1.3.1...v1.4.0) (2026-12-02)


### Features

* account for evaluation outcomes and steps across loads ([#895](https://github.com/verygoodsecurity/starlarky/issues/895)) ([a947297](https://github.com/verygoodsecurity/starlarky/commit/a947297d0ad409dbc5301b2672e047825df8c19a))
* expose evaluation metadata through JSR-223 ([#896](https://github.com/verygoodsecurity/starlarky/issues/896)) ([9abc88e](https://github.com/verygoodsecurity/starlarky/commit/9abc88e588a478ab3aa6a47a64be9c09b6c1f762))
* expose evaluation steps and limits in the CLI ([#897](https://github.com/verygoodsecurity/starlarky/issues/897)) ([0c01ecb](https://github.com/verygoodsecurity/starlarky/commit/0c01ecb0575c3203116e9f99210331b45d9e7657))
* give Java hosts typed Starlark evaluation settings ([#894](https://github.com/verygoodsecurity/starlarky/issues/894)) ([727f4f2](https://github.com/verygoodsecurity/starlarky/commit/727f4f22dca0244bc42bb4501afc7e2101672f72))
* **larky:** scoped host computations, shared Java HTTP request code and protocol short circuits ([#904](https://github.com/verygoodsecurity/starlarky/issues/904)) ([cf79be8](https://github.com/verygoodsecurity/starlarky/commit/cf79be89df3bf29dd4b33d45499fd72621ba9357))
* speed up native libraries and support ordered response headers ([#903](https://github.com/verygoodsecurity/starlarky/issues/903)) ([2ed9717](https://github.com/verygoodsecurity/starlarky/commit/2ed97175534b0ea76426b7570cae135bab9e8d82))


### Bug Fixes

* distinguish bundled libraries from host resource streams ([#893](https://github.com/verygoodsecurity/starlarky/issues/893)) ([adae16e](https://github.com/verygoodsecurity/starlarky/commit/adae16ea33faa30bc5b72cee6eb35253c119c3ad))
* make compiled regex patterns safe to share ([#902](https://github.com/verygoodsecurity/starlarky/issues/902)) ([bb31907](https://github.com/verygoodsecurity/starlarky/commit/bb31907b985b5b979289b1f0d4cee6345249041b))
* run struct and property callbacks on the current evaluation's thread; add StarlarkInterop ([#849](https://github.com/verygoodsecurity/starlarky/issues/849)) ([8392399](https://github.com/verygoodsecurity/starlarky/commit/839239964bd56962186308873fbf267c3acf630c))
* use the executing Starlark thread at call sites ([#901](https://github.com/verygoodsecurity/starlarky/issues/901)) ([44d00ba](https://github.com/verygoodsecurity/starlarky/commit/44d00bae861d900a036d159967a2276c2dc3382e))


### Performance Improvements

* **larky:** RSA, HMAC and library-load work in Java for 1.4 ([#908](https://github.com/verygoodsecurity/starlarky/issues/908)) ([7da67e8](https://github.com/verygoodsecurity/starlarky/commit/7da67e846ba7f703b582de2bb6f1a8a730041758))


### Miscellaneous Chores

* **deps:** Lock file maintenance RL-586 ([#915](https://github.com/verygoodsecurity/starlarky/issues/915)) ([f7fcd07](https://github.com/verygoodsecurity/starlarky/commit/f7fcd074bfdfe4d5b6cd529506b3c118be64cbdc))
* **deps:** Update GitHub Actions RL-586 ([#910](https://github.com/verygoodsecurity/starlarky/issues/910)) ([dbf66cb](https://github.com/verygoodsecurity/starlarky/commit/dbf66cb3a49c9446d05fd203352ea75898d7fbe3))


### Continuous Integration

* key the GraalVM cache by version, save it after install and retry its download ([#919](https://github.com/verygoodsecurity/starlarky/issues/919)) ([e404167](https://github.com/verygoodsecurity/starlarky/commit/e404167d1d2beb471477c55a6cedcfbc4bbd18f7))

## [1.3.1](https://github.com/verygoodsecurity/starlarky/compare/v1.3.0...v1.3.1) (2026-12-01)


### Bug Fixes

* **deps:** Update com.google dependencies to v2.53.0 RL-586 ([#912](https://github.com/verygoodsecurity/starlarky/issues/912)) ([0028369](https://github.com/verygoodsecurity/starlarky/commit/00283696c16f9115daeab9a08a7bdbf74fc9a01b))
* **deps:** Update crypto dependencies to v1.87 RL-586 ([#913](https://github.com/verygoodsecurity/starlarky/issues/913)) ([eabbcb5](https://github.com/verygoodsecurity/starlarky/commit/eabbcb52a73b213f9ed8f548af5ff3064827998b))
* **deps:** Update Java runtime minor and patch updates RL-586 ([#914](https://github.com/verygoodsecurity/starlarky/issues/914)) ([dcd06b6](https://github.com/verygoodsecurity/starlarky/commit/dcd06b6a427cd00f1bdf4c654d6a935712f00785))
* make the Python shim's load() bind symbols as Starlark does ([#907](https://github.com/verygoodsecurity/starlarky/issues/907)) ([35e66af](https://github.com/verygoodsecurity/starlarky/commit/35e66af330019973ee58dad9eab02a38e621c908))


### Miscellaneous Chores

* **deps:** Update dependency org.graalvm.buildtools:native-maven-plugin to v1.1.19 RL-586 ([#911](https://github.com/verygoodsecurity/starlarky/issues/911)) ([3daee3a](https://github.com/verygoodsecurity/starlarky/commit/3daee3a1b9056975d43263da3e2e8504a9da5e5a))


### Tests

* **libstarlark:** make PrinterTest's stack overflow independent of JIT state ([#810](https://github.com/verygoodsecurity/starlarky/issues/810)) ([9c182be](https://github.com/verygoodsecurity/starlarky/commit/9c182be66f56af39ccf039f9928dd605d0a45547))


### Continuous Integration

* build no pylarky wheel for pre-release tags ([#909](https://github.com/verygoodsecurity/starlarky/issues/909)) ([96a4358](https://github.com/verygoodsecurity/starlarky/commit/96a435838ff64ab8baf0fb14aa1a37d281da4fc8))
* seed native build caches from master and only restore them on pull requests ([#916](https://github.com/verygoodsecurity/starlarky/issues/916)) ([c7a8fda](https://github.com/verygoodsecurity/starlarky/commit/c7a8fda61f2375a492a5dbff9d658418f28b4992))

## [1.3.0](https://github.com/verygoodsecurity/starlarky/compare/v1.2.0...v1.3.0) (2026-11-19)


### Features

* **jsr223:** implement javax.script.Invocable on the engine ([#866](https://github.com/verygoodsecurity/starlarky/issues/866)) ([57772dd](https://github.com/verygoodsecurity/starlarky/commit/57772dd7bf3c8fcf4a8576f8ad9a5e267fd0e46b))


### Bug Fixes

* **deps:** Update crypto dependencies to v4.0.3 RL-586 ([#869](https://github.com/verygoodsecurity/starlarky/issues/869)) ([8abf5d8](https://github.com/verygoodsecurity/starlarky/commit/8abf5d8e436030624a494c4816f98cf7ccc4d2ee))
* **deps:** Update Java runtime minor and patch updates RL-586 ([#871](https://github.com/verygoodsecurity/starlarky/issues/871)) ([45ad216](https://github.com/verygoodsecurity/starlarky/commit/45ad21699632d206a3e32f42806d21ca69142260))
* keep script PEM data away from java.util.Base64's basic decoder ([#868](https://github.com/verygoodsecurity/starlarky/issues/868)) ([d28b2f7](https://github.com/verygoodsecurity/starlarky/commit/d28b2f797b9193a7e74d4fea381ecd434e9c1b9b))


### Miscellaneous Chores

* **deps:** Update dependency org.ow2.asm:asm to v9.11.1 RL-586 ([#870](https://github.com/verygoodsecurity/starlarky/issues/870)) ([de117d8](https://github.com/verygoodsecurity/starlarky/commit/de117d89e608921129e6a6992f352d6ccfa1e619))


### Continuous Integration

* drop ilammy/msvc-dev-cmd from the Windows native build ([#860](https://github.com/verygoodsecurity/starlarky/issues/860)) ([ed015c0](https://github.com/verygoodsecurity/starlarky/commit/ed015c0f94eb95d2ec4992334a0f6f12fdd60296))

## [1.2.0](https://github.com/verygoodsecurity/starlarky/compare/v1.1.0...v1.2.0) (2026-11-16)


### Features

* port python-jose 3.5.0's jwt module to @vendor//jose ([#779](https://github.com/verygoodsecurity/starlarky/issues/779)) ([9fb96a2](https://github.com/verygoodsecurity/starlarky/commit/9fb96a20999583300c142b3c6af479e7864b6fed))


### Bug Fixes

* a load() takes a module from the evaluator environment only when the entry is a Module ([#845](https://github.com/verygoodsecurity/starlarky/issues/845)) ([d45635e](https://github.com/verygoodsecurity/starlarky/commit/d45635e4076c2c619dc9551762660d0dae4fccb0))
* **deps:** Update com.google dependencies RL-586 ([#852](https://github.com/verygoodsecurity/starlarky/issues/852)) ([460ee62](https://github.com/verygoodsecurity/starlarky/commit/460ee620840bee8cfe5d2aa0eeb64c17167748c6))
* **deps:** Update dependency org.graalvm.sdk:graal-sdk to v25.5.5.0.3 RL-586 ([#853](https://github.com/verygoodsecurity/starlarky/issues/853)) ([34bbe56](https://github.com/verygoodsecurity/starlarky/commit/34bbe565d996cfba77a03eda7da8db611e31b832))
* **deps:** Update dependency org.jline:jline to v4 RL-586 ([#855](https://github.com/verygoodsecurity/starlarky/issues/855)) ([734b793](https://github.com/verygoodsecurity/starlarky/commit/734b7937361202adbbb9d090b8f2cc26f3a10a4e))
* **deps:** Update Java runtime minor and patch updates RL-586 ([#854](https://github.com/verygoodsecurity/starlarky/issues/854)) ([59d3e11](https://github.com/verygoodsecurity/starlarky/commit/59d3e111c84df0f074df1174ad8530352c5d1685))
* **jsr223:** keep eval(ScriptContext)'s exception type; document the refusal ([#841](https://github.com/verygoodsecurity/starlarky/issues/841)) ([1c3a613](https://github.com/verygoodsecurity/starlarky/commit/1c3a6137cb407dd101ee27a634ed1ead9f7fcd35))
* make Crypto.Hash.HMAC copy() work ([#857](https://github.com/verygoodsecurity/starlarky/issues/857)) ([1dad31b](https://github.com/verygoodsecurity/starlarky/commit/1dad31b062aa8d498c08b14cbc55cf30cc0d1936))
* raise a new StopIteration each time instead of a shared one ([#847](https://github.com/verygoodsecurity/starlarky/issues/847)) ([43fdbf8](https://github.com/verygoodsecurity/starlarky/commit/43fdbf8059cff1a16a033aba8a6804bced5eaa63))
* turn the loaded-module cache off by default ([#846](https://github.com/verygoodsecurity/starlarky/issues/846)) ([d71682d](https://github.com/verygoodsecurity/starlarky/commit/d71682d53a3ff8526e520a0dacac1f9c9563173e))


### Documentation

* AR-192 configure agent and security guidance (starlarky) ([#838](https://github.com/verygoodsecurity/starlarky/issues/838)) ([cc5382e](https://github.com/verygoodsecurity/starlarky/commit/cc5382e783a79eaf67fc66449485de1ea8cb8725))
* **AR-192:** add shared review baseline to Starlarky guidance ([cc5382e](https://github.com/verygoodsecurity/starlarky/commit/cc5382e783a79eaf67fc66449485de1ea8cb8725))


### Miscellaneous Chores

* **deps:** Lock file maintenance RL-586 ([#856](https://github.com/verygoodsecurity/starlarky/issues/856)) ([2886c90](https://github.com/verygoodsecurity/starlarky/commit/2886c906df98db449784f6aa00c93d3f5fbac4b4))
* **deps:** Update dependency com.google.guava:guava-testlib to v33.8.0-jre RL-586 ([#850](https://github.com/verygoodsecurity/starlarky/issues/850)) ([79c731e](https://github.com/verygoodsecurity/starlarky/commit/79c731e497ea4e59a0e06df4c9841d72fa13c29e))
* **deps:** Update GitHub Actions RL-586 ([#851](https://github.com/verygoodsecurity/starlarky/issues/851)) ([70a248d](https://github.com/verygoodsecurity/starlarky/commit/70a248d4cfe537271e257acaa1d770ef6ffeea77))


### Tests

* build the REPL test's terminal like the REPL does, so it passes on JLine 4 ([#859](https://github.com/verygoodsecurity/starlarky/issues/859)) ([44c7bd7](https://github.com/verygoodsecurity/starlarky/commit/44c7bd7e6185e60a0c9ac8d3ae0e56410dc466f7))
* fail the build on new state that makes loaded modules unsafe to share ([#848](https://github.com/verygoodsecurity/starlarky/issues/848)) ([125a0e2](https://github.com/verygoodsecurity/starlarky/commit/125a0e2909ff9ef8bc0b7ccfce9469460699aa23))


### Continuous Integration

* build the native runlarky binary for macOS and Windows on release tags ([#842](https://github.com/verygoodsecurity/starlarky/issues/842)) ([e745a51](https://github.com/verygoodsecurity/starlarky/commit/e745a515a481855743b8274326e1bdc5dab998ee))
* publish the runlarky binary as ghcr.io/verygoodsecurity/larky on release tags ([#843](https://github.com/verygoodsecurity/starlarky/issues/843)) ([d1beaea](https://github.com/verygoodsecurity/starlarky/commit/d1beaeaeae7f688a43f3d9cb2df4c191b524035e))

## [1.1.0](https://github.com/verygoodsecurity/starlarky/compare/v1.0.0...v1.1.0) (2026-11-12)


### Features

* **jsr223:** an engine can be built to refuse a context's global scope ([#836](https://github.com/verygoodsecurity/starlarky/issues/836)) ([81f8d67](https://github.com/verygoodsecurity/starlarky/commit/81f8d67b48d446952e813fa2e80f4df1ef65f9cd))
* **vgs:** @vgs//agent_gateway session for Agent Web Gateway functions ([#834](https://github.com/verygoodsecurity/starlarky/issues/834)) ([5285c5e](https://github.com/verygoodsecurity/starlarky/commit/5285c5e3ca1fbbed7d99cf06070c0c9e8bee1fea))
* **vgs:** a host can give one run its own @vgs// module providers ([#835](https://github.com/verygoodsecurity/starlarky/issues/835)) ([dd87a3e](https://github.com/verygoodsecurity/starlarky/commit/dd87a3ef5492c448c2798b863c4de41fe920a71f))

## [1.0.0](https://github.com/verygoodsecurity/starlarky/compare/v0.17.1...v1.0.0) (2026-11-09)


### ⚠ BREAKING CHANGES

* Load native modules only from their own namespace ([#732](https://github.com/verygoodsecurity/starlarky/issues/732))
* Limit ints to 65,536 bits ([#719](https://github.com/verygoodsecurity/starlarky/issues/719))
* Fix bytes and bytearray semantics ([#712](https://github.com/verygoodsecurity/starlarky/issues/712))
* the libstarlark and larky jars are built for Java 21 (class file version 65); consumers need Java 21 or later.

### Features

* Accept type annotations in Larky scripts ([#724](https://github.com/verygoodsecurity/starlarky/issues/724)) ([0fd5a57](https://github.com/verygoodsecurity/starlarky/commit/0fd5a5710cbfa3ed7352d29f525817e613fafc0c))
* Add Python's format(value, format_spec) built-in to Larky ([#723](https://github.com/verygoodsecurity/starlarky/issues/723)) ([84ea310](https://github.com/verygoodsecurity/starlarky/commit/84ea3103ecc4ac4a5d343b5281802d87e1f02d18))
* Format str % args as Python does in Larky ([#722](https://github.com/verygoodsecurity/starlarky/issues/722)) ([ee3ef57](https://github.com/verygoodsecurity/starlarky/commit/ee3ef57ed0d17b9391e674bb8576103aae318ee0))
* Limit ints to 65,536 bits ([#719](https://github.com/verygoodsecurity/starlarky/issues/719)) ([1c2fdcc](https://github.com/verygoodsecurity/starlarky/commit/1c2fdcc8c06d8087efc4262dd079211fa89efb6e))
* Load a script's named files as separate modules, cached per namespace, with errors at the script's own line ([#731](https://github.com/verygoodsecurity/starlarky/issues/731)) ([16bc351](https://github.com/verygoodsecurity/starlarky/commit/16bc351c9a739bb746f8a766d3270e93ac1d06d7))
* port pydukpt 0.1.0 as @vendor//pydukpt ([#783](https://github.com/verygoodsecurity/starlarky/issues/783)) ([355dcf9](https://github.com/verygoodsecurity/starlarky/commit/355dcf9844f434590cc2ca3ce529e403f89e709b))
* reject a ShortCircuitResponse that does not wrap a protocol response ([#771](https://github.com/verygoodsecurity/starlarky/issues/771)) ([ee31cde](https://github.com/verygoodsecurity/starlarky/commit/ee31cdef7eeba66f00b519ae83493b006c2f67dc))
* replace the runner's REPL with a Larky REPL ([763c9dd](https://github.com/verygoodsecurity/starlarky/commit/763c9dd16675113edf41244c787bb035df3ebb74))
* Update libstarlark to Bazel bd258719f and require Java 21 ([#704](https://github.com/verygoodsecurity/starlarky/issues/704)) ([28a3988](https://github.com/verygoodsecurity/starlarky/commit/28a39885e0ab870591aca73e5d63934b5112c197))


### Bug Fixes

* accept vault storage names in any case ([#808](https://github.com/verygoodsecurity/starlarky/issues/808)) ([faec192](https://github.com/verygoodsecurity/starlarky/commit/faec192faa9a444d9aaada0e421347875f1b576f))
* build Larky's .star modules into the native runner ([763c9dd](https://github.com/verygoodsecurity/starlarky/commit/763c9dd16675113edf41244c787bb035df3ebb74))
* decode utf-8 in codecs.decode as CPython does ([#806](https://github.com/verygoodsecurity/starlarky/issues/806)) ([7407267](https://github.com/verygoodsecurity/starlarky/commit/740726766f9b4b86cdd72df70974d57239629faa))
* decompress zlib output past 16 MiB, cap it explicitly, keep loop-limit errors ([#784](https://github.com/verygoodsecurity/starlarky/issues/784)) ([73bcce7](https://github.com/verygoodsecurity/starlarky/commit/73bcce7139a2e22bbfa5dada5cc7dbd2b5efa667))
* **deps:** resolve jackson and httpcomponents to versions without advisories ([#827](https://github.com/verygoodsecurity/starlarky/issues/827)) ([4719dab](https://github.com/verygoodsecurity/starlarky/commit/4719dabb0aabda9666b926a7551d986b19172769))
* **deps:** Update com.google dependencies RL-586 ([#801](https://github.com/verygoodsecurity/starlarky/issues/801)) ([05e055a](https://github.com/verygoodsecurity/starlarky/commit/05e055a3f7c0de98f05e1a0e31d0a0e690690891))
* **deps:** Update com.google dependencies RL-586 ([#824](https://github.com/verygoodsecurity/starlarky/issues/824)) ([c04b5a9](https://github.com/verygoodsecurity/starlarky/commit/c04b5a995c93a5b13106dbe46a88ecea960e26a2))
* **deps:** Update dependency org.graalvm.buildtools:native-maven-plugin to v1.1.18 RL-586 ([#821](https://github.com/verygoodsecurity/starlarky/issues/821)) ([ac26392](https://github.com/verygoodsecurity/starlarky/commit/ac263925a11ee9116d6592ebd99c6a34434a70e1))
* **deps:** Update dependency org.graalvm.sdk:graal-sdk to v25 RL-586 ([#752](https://github.com/verygoodsecurity/starlarky/issues/752)) ([2c586de](https://github.com/verygoodsecurity/starlarky/commit/2c586de4e4fcf9d3793312740b05783d50771437))
* encode only JSON types in json.dumps and add default= ([#774](https://github.com/verygoodsecurity/starlarky/issues/774)) ([c5aa73c](https://github.com/verygoodsecurity/starlarky/commit/c5aa73c90598bfeadfe01a0cf34ebe9b6ba179a5))
* Fix bytes and bytearray semantics ([#712](https://github.com/verygoodsecurity/starlarky/issues/712)) ([7565726](https://github.com/verygoodsecurity/starlarky/commit/7565726afdc7754ab813c1fd6293fdd06f44f2c8))
* Fix bytes repr and codecs; test Padding.unpad with pycryptodome's inputs ([#718](https://github.com/verygoodsecurity/starlarky/issues/718)) ([5aae553](https://github.com/verygoodsecurity/starlarky/commit/5aae553f06460f4e344060759165b6d8698ae714))
* Fix OpenPGP MPI encoding and base32 ([#711](https://github.com/verygoodsecurity/starlarky/issues/711)) ([e75296d](https://github.com/verygoodsecurity/starlarky/commit/e75296defeda19e3b9e0d12d8a602f7bac5cf6d0))
* Give bytes and bytearray Starlark type names via @StarlarkBuiltin ([#707](https://github.com/verygoodsecurity/starlarky/issues/707)) ([df2fa24](https://github.com/verygoodsecurity/starlarky/commit/df2fa244762b5e85f024179321c43624095cf52b))
* Isolate scripts: immutable built-in types, per-evaluation XML namespaces, safe() fixes ([#710](https://github.com/verygoodsecurity/starlarky/issues/710)) ([63228e6](https://github.com/verygoodsecurity/starlarky/commit/63228e629fdcfd6f9f63b3a361e8241614d612d9))
* let safe() calls nest ([#795](https://github.com/verygoodsecurity/starlarky/issues/795)) ([f97e536](https://github.com/verygoodsecurity/starlarky/commit/f97e536c8f200e7614dba26f72af99b71b7f87c6))
* Load native modules only from their own namespace ([#732](https://github.com/verygoodsecurity/starlarky/issues/732)) ([b0d93f7](https://github.com/verygoodsecurity/starlarky/commit/b0d93f7c980b09f317486545a823454add45265b))
* make larky.property a descriptor and support struct descriptors ([#770](https://github.com/verygoodsecurity/starlarky/issues/770)) ([045014d](https://github.com/verygoodsecurity/starlarky/commit/045014db73b2c55038db4ade4675e9cc7bb32d29))
* make random follow CPython and stop hanging on getrandbits(0) ([#773](https://github.com/verygoodsecurity/starlarky/issues/773)) ([bc58c18](https://github.com/verygoodsecurity/starlarky/commit/bc58c18d4d288140191c90ebc864b8d04a2ac34a))
* Match Python in str search bounds and Unicode case mapping ([#714](https://github.com/verygoodsecurity/starlarky/issues/714)) ([0614acb](https://github.com/verygoodsecurity/starlarky/commit/0614acbef8cf1aac33e043f74427788adbd1910e))
* register Larky's Starlark classes for reflection in the native runner ([#777](https://github.com/verygoodsecurity/starlarky/issues/777)) ([eb7e1db](https://github.com/verygoodsecurity/starlarky/commit/eb7e1db52f83f3fd67d14a96baba5a277a78320e))
* say a test-only module is test-only when a script loads it ([#776](https://github.com/verygoodsecurity/starlarky/issues/776)) ([92774f0](https://github.com/verygoodsecurity/starlarky/commit/92774f029ade3f2ffaead22507422e603ba6065c)), closes [#120](https://github.com/verygoodsecurity/starlarky/issues/120)


### Performance Improvements

* Cache compiled programs and loaded modules ([#729](https://github.com/verygoodsecurity/starlarky/issues/729)) ([50ea9b4](https://github.com/verygoodsecurity/starlarky/commit/50ea9b49bbc6528ab1f19c0f23015aec140659a5))
* Read the clock on every 64th expiration check, and make the interval configurable ([#721](https://github.com/verygoodsecurity/starlarky/issues/721)) ([7151d82](https://github.com/verygoodsecurity/starlarky/commit/7151d82d2aea10751429ff19c38bdf70e0992099))
* Remove per-request work from Larky evaluations ([#720](https://github.com/verygoodsecurity/starlarky/issues/720)) ([47ddbff](https://github.com/verygoodsecurity/starlarky/commit/47ddbffbae6b455d4267396dc7f62b659e38a712))


### Documentation

* show a host-owned module that keeps a key alias out of the customer's script ([#781](https://github.com/verygoodsecurity/starlarky/issues/781)) ([8696b0b](https://github.com/verygoodsecurity/starlarky/commit/8696b0b041fc611a2daae069dc9bdc9d8958336e))


### Miscellaneous Chores

* **deps:** Lock file maintenance RL-586 ([#758](https://github.com/verygoodsecurity/starlarky/issues/758)) ([b20862e](https://github.com/verygoodsecurity/starlarky/commit/b20862e3c2f9c8f47d266862db1cc6e203aa12dd))
* **deps:** Lock file maintenance RL-586 ([#825](https://github.com/verygoodsecurity/starlarky/issues/825)) ([9830aff](https://github.com/verygoodsecurity/starlarky/commit/9830aff580007fabd11c471c39fa184211de726b))
* **deps:** Pin dependencies RL-586 ([#671](https://github.com/verygoodsecurity/starlarky/issues/671)) ([868cced](https://github.com/verygoodsecurity/starlarky/commit/868cced3175ded9417784edf33f57200e554acaa))
* **deps:** Update dependency com.google.testparameterinjector:test-parameter-injector to v1.25 RL-586 ([#823](https://github.com/verygoodsecurity/starlarky/issues/823)) ([8fe1cd0](https://github.com/verygoodsecurity/starlarky/commit/8fe1cd0ddc60751f9a68a5299b594154ad1f3502))
* **deps:** Update dependency org.codehaus.mojo:build-helper-maven-plugin to v3.6.2 RL-586 ([#800](https://github.com/verygoodsecurity/starlarky/issues/800)) ([378b5ab](https://github.com/verygoodsecurity/starlarky/commit/378b5abe356a7d64f615afa7ff8342a465159ed2))
* **deps:** Update GitHub Actions RL-586 ([#798](https://github.com/verygoodsecurity/starlarky/issues/798)) ([ac69b01](https://github.com/verygoodsecurity/starlarky/commit/ac69b01f8a5f9b6cfeace61186914354a3133b40))
* **deps:** Update mikepenz/action-junit-report action to v6.6.2 RL-586 ([#820](https://github.com/verygoodsecurity/starlarky/issues/820)) ([20b6a6e](https://github.com/verygoodsecurity/starlarky/commit/20b6a6efc89ca6fc7123d050a60cba5dc89fdc52))
* **deps:** Update Test and dev dependencies RL-586 ([#799](https://github.com/verygoodsecurity/starlarky/issues/799)) ([9b4c599](https://github.com/verygoodsecurity/starlarky/commit/9b4c59978666c44b0f5bae7070430c51eccd300e))
* record which upstream version each vendored and stdlib port came from ([#780](https://github.com/verygoodsecurity/starlarky/issues/780)) ([cc17aa2](https://github.com/verygoodsecurity/starlarky/commit/cc17aa238db28751cfc44de730ecc6ee1d7f47f8))


### Code Refactoring

* Move the expiration check into StarlarkThread.checkExpired ([#708](https://github.com/verygoodsecurity/starlarky/issues/708)) ([a2c0d74](https://github.com/verygoodsecurity/starlarky/commit/a2c0d74e860db92b73a41eaf7c21e733bb723385))


### Build System

* build the native runner with GraalVM 25.4 and native-maven-plugin 1.1.17 ([#809](https://github.com/verygoodsecurity/starlarky/issues/809)) ([749737d](https://github.com/verygoodsecurity/starlarky/commit/749737de48ea7e6a1e2da3536a400bf7a399591e))
* Move VGS libstarlark sources to src/main/vgs and run .star tests under Maven ([#709](https://github.com/verygoodsecurity/starlarky/issues/709)) ([3dece7e](https://github.com/verygoodsecurity/starlarky/commit/3dece7e0dd8c87965a68680fd53192b9b3ff8f2d))
* Replace Poetry with uv for pylarky ([#759](https://github.com/verygoodsecurity/starlarky/issues/759)) ([561c00e](https://github.com/verygoodsecurity/starlarky/commit/561c00e412a2f464e1de2ff956be227f3eb69920))
* require JDK 21 and Maven 3.9 at the start of the build ([#778](https://github.com/verygoodsecurity/starlarky/issues/778)) ([c830344](https://github.com/verygoodsecurity/starlarky/commit/c830344740de81eb2648b29666e998e5ebe3182a)), closes [#507](https://github.com/verygoodsecurity/starlarky/issues/507)

## [0.17.1](https://github.com/verygoodsecurity/starlarky/compare/v0.17.0...v0.17.1) (2026-10-02)


### Miscellaneous Chores

* [LARKY-1] align renovate config with card-on-file and calm ([#739](https://github.com/verygoodsecurity/starlarky/issues/739)) ([8fe7176](https://github.com/verygoodsecurity/starlarky/commit/8fe71761c1e5950f169e9f0cbfa5fadd856e0ee7))


### Continuous Integration

* Publish libstarlark and larky to GitHub Packages on release tags ([#741](https://github.com/verygoodsecurity/starlarky/issues/741)) ([ad74bc0](https://github.com/verygoodsecurity/starlarky/commit/ad74bc07b806bc2cda28b2145ec6191a8a88d251))

## [0.17.0](https://github.com/verygoodsecurity/starlarky/compare/v0.16.0...v0.17.0) (2026-10-02)


### Features

* add @vgs//proxy with ShortCircuitResponse ([#705](https://github.com/verygoodsecurity/starlarky/issues/705)) ([d61aa36](https://github.com/verygoodsecurity/starlarky/commit/d61aa36e9f72fecd14e99ba7c8a84363b1beaa1e))


### Continuous Integration

* add semgrep SAST workflow ([fe5260d](https://github.com/verygoodsecurity/starlarky/commit/fe5260d58512b434d2fab30a335207711a78ccdb))

## [0.16.0](https://github.com/verygoodsecurity/starlarky/compare/v0.15.2...v0.16.0) (2026-02-03)


### Features

* **compatibility:** Expose the Python `__LENGTH_HINT__` magic method in `PyProtocols`. This is used to help identify how many items a particular iterator will possess. ([ad6430d](https://github.com/verygoodsecurity/starlarky/commit/ad6430d5c7632a4a53eb1640f08b80225b70564f))
* **compat:** mimic python's builtins.callable + builtins.reversed + builtins.NotImplemented for easier porting. ([5a21a5a](https://github.com/verygoodsecurity/starlarky/commit/5a21a5a0f2a776add19ad56d5e22ea6df270d865))


### Bug Fixes

* add apt-get update for dist-linux step ([#23](https://github.com/verygoodsecurity/starlarky/issues/23)) ([1303b01](https://github.com/verygoodsecurity/starlarky/commit/1303b0195f5385f1eddf958e79b928a0170f4bcf))
* **bug:** When using a BufferedBlockCipher, check if there's any further buffer left over before calling doFinal. ([#311](https://github.com/verygoodsecurity/starlarky/issues/311)) ([d419b6b](https://github.com/verygoodsecurity/starlarky/commit/d419b6b3c2b6c5dcfba9001b485ef93f9b352ae8))
* Dockerfile to reduce vulnerabilities ([#247](https://github.com/verygoodsecurity/starlarky/issues/247)) ([e66bc94](https://github.com/verygoodsecurity/starlarky/commit/e66bc9430206b52b9ba9f83682dbe218ca5c8a65))
* Dockerfile to reduce vulnerabilities ([#376](https://github.com/verygoodsecurity/starlarky/issues/376)) ([4d3625f](https://github.com/verygoodsecurity/starlarky/commit/4d3625febc00d7d85bc825b1121a0a69558e0a70))
* larky/pom.xml to reduce vulnerabilities ([#318](https://github.com/verygoodsecurity/starlarky/issues/318)) ([1606337](https://github.com/verygoodsecurity/starlarky/commit/1606337220fec3b654dbd91e26efd0d0d0bc2103))
* runlarky/pom.xml to reduce vulnerabilities ([#333](https://github.com/verygoodsecurity/starlarky/issues/333)) ([3e41b48](https://github.com/verygoodsecurity/starlarky/commit/3e41b48afeba7ef0f874128fd962525bcda0ead7))
* **SD-4274:** gha migration ([#696](https://github.com/verygoodsecurity/starlarky/issues/696)) ([2b542ad](https://github.com/verygoodsecurity/starlarky/commit/2b542ad7c11d1b29d424558384557974f35992e9))
* upgrade com.google.auto.value:auto-value-annotations from 1.8.2 to 1.9 ([#236](https://github.com/verygoodsecurity/starlarky/issues/236)) ([4df5084](https://github.com/verygoodsecurity/starlarky/commit/4df50846b50daa15c4dfd711833999f53eec0475))
* upgrade com.google.crypto.tink:tink from 1.5.0 to 1.6.1 ([#174](https://github.com/verygoodsecurity/starlarky/issues/174)) ([cbe6ef8](https://github.com/verygoodsecurity/starlarky/commit/cbe6ef814d342722616678b342d92af85af4c805))
* upgrade com.google.flogger:flogger-system-backend from 0.7.1 to 0.7.2 ([#233](https://github.com/verygoodsecurity/starlarky/issues/233)) ([b3c5e96](https://github.com/verygoodsecurity/starlarky/commit/b3c5e96962a5b144f22fdd37383c15b3909784a1))
* upgrade com.google.guava:guava from 30.1-jre to 30.1.1-jre ([#98](https://github.com/verygoodsecurity/starlarky/issues/98)) ([e355aae](https://github.com/verygoodsecurity/starlarky/commit/e355aae939a1019bf4fa26ff8ec3b88dd458c948))
* upgrade com.google.re2j:re2j from 1.5 to 1.6 ([#94](https://github.com/verygoodsecurity/starlarky/issues/94)) ([9206e2b](https://github.com/verygoodsecurity/starlarky/commit/9206e2b32a91684cf25f889743dba621c5441405))
* upgrade junit:junit from 4.13.1 to 4.13.2 ([#85](https://github.com/verygoodsecurity/starlarky/issues/85)) ([3f0fa6b](https://github.com/verygoodsecurity/starlarky/commit/3f0fa6b4fc625f448735c2c13cf2bf898ad65f21))
* upgrade org.bouncycastle:bcprov-debug-jdk15to18 from 1.69 to 1.70 ([#229](https://github.com/verygoodsecurity/starlarky/issues/229)) ([8c77aeb](https://github.com/verygoodsecurity/starlarky/commit/8c77aebc869a80bfbdc61fecb8d7d0efe69bca99))
* upgrade org.projectlombok:lombok from 1.18.20 to 1.18.22 ([#193](https://github.com/verygoodsecurity/starlarky/issues/193)) ([0f01e5f](https://github.com/verygoodsecurity/starlarky/commit/0f01e5f1fbd51f3522158826366afab61a39562f))


### Miscellaneous Chores

* `PoorManGenerator` move to `larky` and rename to `DeterministicGenerator` ([ad6430d](https://github.com/verygoodsecurity/starlarky/commit/ad6430d5c7632a4a53eb1640f08b80225b70564f))
