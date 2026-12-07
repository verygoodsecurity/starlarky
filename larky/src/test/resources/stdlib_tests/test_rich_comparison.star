"""Comparison operators on class instances and structs, checked against CPython 3.

Each test records which special methods run, in order, and compares that and
the result with what CPython 3 does for the same classes. Intended differences:
a comparison's result is reduced to a bool, and == / != with None test identity.
"""
load("@stdlib//larky", larky="larky")
load("@stdlib//operator", operator="operator")
load("@stdlib//uuid", uuid="uuid")
load("@stdlib//unittest", unittest="unittest")
load("@vendor//asserts", asserts="asserts")

NotImplemented = larky.SENTINEL


def _recorder(log, name, method, value):
    def f(self, other):
        log.append(name + "." + method)
        return value
    return f


def _cls(log, name, bases=(), **methods):
    ns = {}
    for method, value in methods.items():
        ns[method] = _recorder(log, name, method, value)
    return type(name, bases, ns)


def _struct(log, name, **methods):
    s = larky.mutablestruct(__name__=name, __class__=name)
    for method, value in methods.items():
        setattr(s, method, _struct_method(log, name, method, value))
    return s


def _struct_method(log, name, method, value):
    def f(other):
        log.append(name + "." + method)
        return value
    return f


def _test_ordering_runs_its_own_method():
    # R1: a > b is a.__gt__(b), not "not a.__lt__(b)"; <= and >= run __le__ and __ge__.
    log = []
    A = _cls(log, "A", __gt__=True, __lt__=True, __le__=False, __ge__=False)
    a, b = A(), A()
    asserts.assert_that(a > b).is_true()
    asserts.assert_that(a <= b).is_false()
    asserts.assert_that(a >= b).is_false()
    asserts.assert_that(log).is_equal_to(["A.__gt__", "A.__le__", "A.__ge__"])


def _test_ordering_without_methods_fails():
    # R1: no __lt__ on either side is a TypeError, not "equal".
    A = type("A", (), {})
    asserts.assert_fails(lambda: A() < A(), "TypeError: '<' not supported between instances of 'A' and 'A'")
    s = larky.mutablestruct(__class__="S")
    asserts.assert_fails(lambda: s >= s, "TypeError: '>=' not supported")


def _test_sorting_uses_lt():
    log = []
    def lt(self, other):
        log.append("lt")
        return self.v < other.v
    def init(self, v):
        self.v = v
    A = type("A", (), {"__init__": init, "__lt__": lt})
    asserts.assert_that([x.v for x in sorted([A(3), A(1), A(2)])]).is_equal_to([1, 2, 3])
    asserts.assert_that(min(A(3), A(1)).v).is_equal_to(1)
    asserts.assert_that(len(log) > 0).is_true()


def _test_ne_runs_ne():
    # R2: != is __ne__; without one it is "not __eq__".
    log = []
    A = _cls(log, "A", __eq__=True, __ne__=True)
    asserts.assert_that(A() != A()).is_true()
    asserts.assert_that(log).is_equal_to(["A.__ne__"])
    log.clear()
    B = _cls(log, "B", __eq__=True)
    asserts.assert_that(B() != B()).is_false()
    asserts.assert_that(operator.ne(B(), B())).is_false()
    asserts.assert_that(log).is_equal_to(["B.__eq__", "B.__eq__"])


def _test_same_type_left_operand_first():
    # R3: for two instances of one type, the left operand's method runs first.
    log = []
    a = _struct(log, "a", __lt__=True, __gt__=False)
    b = _struct(log, "b", __lt__=True, __gt__=False)
    asserts.assert_that(a < b).is_true()
    asserts.assert_that(operator.lt(a, b)).is_true()
    asserts.assert_that(log).is_equal_to(["a.__lt__", "a.__lt__"])


def _test_subclass_on_the_right_first():
    # R4: a right operand whose type is a proper subclass runs its reflected method first.
    log = []
    A = _cls(log, "A", __lt__=True)
    B = _cls(log, "B", (A,), __gt__=False)
    asserts.assert_that(A() < B()).is_false()
    asserts.assert_that(log).is_equal_to(["B.__gt__"])


def _test_not_implemented_tries_the_other_side():
    # R5: NotImplemented is "no answer": the other operand is asked, then the default.
    log = []
    A = _cls(log, "A", __eq__=NotImplemented, __lt__=NotImplemented)
    B = _cls(log, "B", __eq__=NotImplemented, __gt__=True)
    a, b = A(), B()
    asserts.assert_that(a == b).is_false()
    asserts.assert_that(a != b).is_true()
    asserts.assert_that(a < b).is_true()
    asserts.assert_that(operator.eq(a, b)).is_false()
    asserts.assert_that(log).is_equal_to([
        "A.__eq__", "B.__eq__",
        "A.__eq__", "B.__eq__",
        "A.__lt__", "B.__gt__",
        "A.__eq__", "B.__eq__",
    ])
    C = _cls([], "C", __lt__=NotImplemented)
    asserts.assert_fails(lambda: C() < C(), "TypeError: '<' not supported")


def _test_uuid_is_not_equal_to_other_types():
    # R5: UUID.__eq__ returns NotImplemented for a non-UUID.
    u = uuid.uuid4()
    s = larky.mutablestruct(v=1)
    asserts.assert_that(u == s).is_false()
    asserts.assert_that(u != s).is_true()
    asserts.assert_that(s in [u]).is_false()
    asserts.assert_that(operator.eq(u, "x")).is_false()
    asserts.assert_that(u == u).is_true()


def _test_primitive_operand_runs_the_objects_method():
    # R6: an int or str operand still reaches the object's (reflected) method.
    log = []
    A = _cls(log, "A", __eq__=True, __gt__=True)
    a = A()
    asserts.assert_that(5 == a).is_true()
    asserts.assert_that(5 < a).is_true()
    asserts.assert_that("s" != a).is_false()
    asserts.assert_that(log).is_equal_to(["A.__eq__", "A.__gt__", "A.__eq__"])
    asserts.assert_fails(lambda: 5 < type("B", (), {})(), "TypeError: '<' not supported between instances of 'int' and 'B'")


def _test_none_is_compared_by_identity():
    # Differs from CPython: Starlark has no "is", so "x == None" tests for None and runs no __eq__.
    log = []
    A = _cls(log, "A", __eq__=True, __ne__=True)
    asserts.assert_that(A() == None).is_false()
    asserts.assert_that(None != A()).is_true()
    asserts.assert_that(log).is_equal_to([])


def _test_same_object_runs_eq():
    # R8: a == a runs __eq__; containment keeps CPython's identity short-cut.
    log = []
    A = _cls(log, "A", __eq__=False)
    a = A()
    asserts.assert_that(a == a).is_false()
    asserts.assert_that(log).is_equal_to(["A.__eq__"])
    asserts.assert_that(a in [a]).is_true()
    asserts.assert_that([a].index(a)).is_equal_to(0)


def _test_result_is_a_bool():
    # R7, by design: Starlark comparisons are bools, so a method's value is reduced with truth().
    A = _cls([], "A", __eq__="x", __lt__=0)
    asserts.assert_that(A() == A()).is_equal_to(True)
    asserts.assert_that(A() < A()).is_equal_to(False)
    asserts.assert_that(operator.eq(A(), A())).is_equal_to(True)


def _testsuite():
    _suite = unittest.TestSuite()
    _suite.addTest(unittest.FunctionTestCase(_test_ordering_runs_its_own_method))
    _suite.addTest(unittest.FunctionTestCase(_test_ordering_without_methods_fails))
    _suite.addTest(unittest.FunctionTestCase(_test_sorting_uses_lt))
    _suite.addTest(unittest.FunctionTestCase(_test_ne_runs_ne))
    _suite.addTest(unittest.FunctionTestCase(_test_same_type_left_operand_first))
    _suite.addTest(unittest.FunctionTestCase(_test_subclass_on_the_right_first))
    _suite.addTest(unittest.FunctionTestCase(_test_not_implemented_tries_the_other_side))
    _suite.addTest(unittest.FunctionTestCase(_test_uuid_is_not_equal_to_other_types))
    _suite.addTest(unittest.FunctionTestCase(_test_primitive_operand_runs_the_objects_method))
    _suite.addTest(unittest.FunctionTestCase(_test_none_is_compared_by_identity))
    _suite.addTest(unittest.FunctionTestCase(_test_same_object_runs_eq))
    _suite.addTest(unittest.FunctionTestCase(_test_result_is_a_bool))
    return _suite


_runner = unittest.TextTestRunner()
_runner.run(_testsuite())
