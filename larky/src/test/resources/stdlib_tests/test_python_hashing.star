"""Hashing of class instances, functions and bound methods, and list ordering, checked against CPython 3.

Python's rule: a class instance hashes by its type's __hash__; by identity when no class in its MRO
defines __hash__ or __eq__; and is unhashable when __hash__ is None, either set so or because a
class defines __eq__ without __hash__. Larky's hash values differ from CPython's (hash(5) is not 5);
only the rule and the dict and set behaviour that follow from it are the same.
"""
load("@stdlib//larky", larky="larky")
load("@stdlib//unittest", unittest="unittest")
load("@vendor//asserts", asserts="asserts")


def _init(self, name):
    self.name = name


def _eq_name(self, other):
    return self.name == other.name


def _hash_name(self):
    return hash(self.name)


def _m(self):
    return self.name


def _cls(name, bases=(), **methods):
    ns = {"__init__": _init, "m": _m}
    ns.update(methods)
    return type(name, bases, ns)


def _test_identity_hash_without_eq():
    P = _cls("P")
    p = P("k")
    d = {p: 1}
    asserts.assert_that(d.get(p)).is_equal_to(1)
    asserts.assert_that(d.get(P("k"), "missing")).is_equal_to("missing")
    asserts.assert_that(len(set([p, p, P("k")]))).is_equal_to(2)
    asserts.assert_that(hash(p)).is_equal_to(hash(p))


def _test_hash_and_eq_find_equal_keys():
    H = _cls("H", __eq__=_eq_name, __hash__=_hash_name)
    d = {H("k"): 1}
    asserts.assert_that(d.get(H("k"), "missing")).is_equal_to(1)
    asserts.assert_that(H("k") in d).is_true()
    asserts.assert_that(len(set([H("k"), H("k"), H("j")]))).is_equal_to(2)
    asserts.assert_that(hash(H("k"))).is_equal_to(hash(hash("k")))


def _test_eq_without_hash_is_unhashable():
    E = _cls("E", __eq__=_eq_name)
    asserts.assert_fails(lambda: {E("k"): 1}, ".*unhashable type: 'E'")
    asserts.assert_fails(lambda: hash(E("k")), ".*unhashable type: 'E'")
    N = _cls("N", __hash__=None)
    asserts.assert_fails(lambda: set([N("k")]), ".*unhashable type: 'N'")


def _test_hash_follows_the_mro():
    H = _cls("H", __eq__=_eq_name, __hash__=_hash_name)
    # A subclass that defines __eq__ without __hash__ has __hash__ None, even if its base hashes.
    E = _cls("E", (H,), __eq__=_eq_name)
    asserts.assert_fails(lambda: hash(E("k")), ".*unhashable type: 'E'")
    # One that defines neither inherits its base's.
    S = _cls("S", (H,))
    asserts.assert_that({H("k"): 1}.get(S("k"), "missing")).is_equal_to(1)
    # One that defines __hash__ is hashable though its base defines only __eq__.
    B = _cls("B", __eq__=_eq_name)
    T = _cls("T", (B,), __hash__=_hash_name)
    asserts.assert_that(len(set([T("k"), T("k")]))).is_equal_to(1)


def _test_hash_must_return_an_int():
    def _str_hash(self):
        return "x"
    X = _cls("X", __hash__=_str_hash)
    asserts.assert_fails(lambda: {X("k"): 1}, ".*__hash__ method should return an integer")
    def _bool_hash(self):
        return True
    Y = _cls("Y", __hash__=_bool_hash)
    asserts.assert_that(hash(Y("k"))).is_equal_to(hash(True))


def _test_bound_methods():
    P = _cls("P")
    a, b = P("a"), P("b")
    asserts.assert_that(a.m == a.m).is_true()
    asserts.assert_that(a.m == b.m).is_false()  # bound to different objects
    asserts.assert_that(len(set([a.m, a.m, b.m]))).is_equal_to(2)
    asserts.assert_that({a.m: 1}.get(a.m)).is_equal_to(1)
    asserts.assert_that(P.m == P.m).is_true()
    # A method is hashable even when the object it is bound to is not.
    E = _cls("E", __eq__=_eq_name)
    asserts.assert_that(len(set([E("k").m]))).is_equal_to(1)


def _test_hash_builtin():
    asserts.assert_that(hash("abc")).is_equal_to(96354)  # Java's String.hashCode
    asserts.assert_that(hash(1)).is_equal_to(hash(1))
    asserts.assert_that(hash((1, "a"))).is_equal_to(hash((1, "a")))
    asserts.assert_fails(lambda: hash([1]), ".*unhashable type: 'list'")
    asserts.assert_fails(lambda: hash({}), ".*unhashable type: 'dict'")


def _test_hash_runs_once_per_hash():
    # Each dict, set and hash() operation calls __hash__ once; the calls are CPython 3's, in order.
    calls = []

    def h(self):
        calls.append(self.name)
        return hash(self.name)

    H = _cls("H", __eq__=_eq_name, __hash__=h)
    a, b = H("a"), H("b")
    d = {a: 1}
    d[b] = 2
    d.get(H("c"))
    _ = a in d
    _ = d[a]
    _ = hash(a)
    _ = set([a, b])
    d.pop(H("c"), None)
    d.setdefault(a, 0)
    _ = (a, 1) in {(b, 1): 0}
    asserts.assert_that(calls).is_equal_to(["a", "b", "c", "a", "a", "a", "a", "b", "c", "a", "b", "a"])

    n = [0]

    def struct_hash():
        n[0] += 1
        return 7

    s = larky.struct(__hash__=struct_hash)
    {s: 1}.get(s)
    hash(s)
    asserts.assert_that(n[0]).is_equal_to(3)


def _test_empty_containers_hash_as_python_does():
    # CPython hashes a key looked up in an empty dict or set, but not one popped from an empty dict.
    calls = []

    def h(self):
        calls.append(self.name)
        return hash(self.name)

    H = _cls("H", __eq__=_eq_name, __hash__=h)
    d = {}
    d.get(H("a"))
    _ = H("b") in d
    _ = H("c") in set()
    d.pop(H("d"), None)
    e = {H("x"): 1}
    e.pop(H("x"))
    e.get(H("e"))
    s = set()
    s.discard(H("f"))
    asserts.assert_fails(lambda: {}[H("g")], ".*not found in dictionary")
    asserts.assert_that(calls).is_equal_to(["a", "b", "c", "x", "x", "e", "f", "g"])

    U = _cls("U", __eq__=_eq_name)
    asserts.assert_fails(lambda: {}[U("u")], ".*unhashable type")
    F = _cls("F", __hash__=_divide_by_zero)
    asserts.assert_fails(lambda: {}.get(F("k")), ".*integer division by zero")


def _divide_by_zero(self):
    return 1 // 0


def _test_failing_hash_is_a_starlark_error():
    F = _cls("F", __hash__=_divide_by_zero)
    asserts.assert_fails(lambda: {F("k"): 1}, ".*integer division by zero")
    asserts.assert_fails(lambda: F("k") in set([1]), ".*integer division by zero")
    asserts.assert_fails(lambda: hash(F("k")), ".*integer division by zero")


def _lt_false(self, other):
    return False


def _test_list_ordering_compares_the_first_unequal_elements():
    # CPython: [a] < [b] is a < b for the first pair that is not ==; neither less is not an error.
    L = _cls("L", __lt__=_lt_false)
    asserts.assert_that([L("a")] < [L("b")]).is_false()
    asserts.assert_that((L("a"),) > (L("b"),)).is_false()  # reflected __lt__
    asserts.assert_fails(lambda: [L("a")] <= [L("b")], ".*'<=' not supported between instances of 'L' and 'L'")
    asserts.assert_that([x[0].name for x in sorted([[L("b")], [L("a")]])]).is_equal_to(["b", "a"])
    asserts.assert_fails(lambda: [1] < ["a"], ".*unsupported comparison: int <=> string")


def _testsuite():
    _suite = unittest.TestSuite()
    _suite.addTest(unittest.FunctionTestCase(_test_identity_hash_without_eq))
    _suite.addTest(unittest.FunctionTestCase(_test_hash_and_eq_find_equal_keys))
    _suite.addTest(unittest.FunctionTestCase(_test_eq_without_hash_is_unhashable))
    _suite.addTest(unittest.FunctionTestCase(_test_hash_follows_the_mro))
    _suite.addTest(unittest.FunctionTestCase(_test_hash_must_return_an_int))
    _suite.addTest(unittest.FunctionTestCase(_test_bound_methods))
    _suite.addTest(unittest.FunctionTestCase(_test_hash_builtin))
    _suite.addTest(unittest.FunctionTestCase(_test_hash_runs_once_per_hash))
    _suite.addTest(unittest.FunctionTestCase(_test_empty_containers_hash_as_python_does))
    _suite.addTest(unittest.FunctionTestCase(_test_failing_hash_is_a_starlark_error))
    _suite.addTest(unittest.FunctionTestCase(_test_list_ordering_compares_the_first_unequal_elements))
    return _suite


_runner = unittest.TextTestRunner()
_runner.run(_testsuite())
