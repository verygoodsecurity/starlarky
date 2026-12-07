"""Headers, a VGSCIMultiDict since 1.4, are still the dict they were where a dict is expected.

Until 1.4 the headers of a request or response were a plain dict, and the pipeline joined
repeated header lines into one value with ",". dict(), dict.update(), ==, | and json.dumps see the
multidict as that dict: each name, as its first line spells it, with its value, or its values
joined with "," if it repeats.
"""
load("@stdlib//json", "json")
load("@stdlib//operator", "operator")
load("@stdlib//unittest", unittest="unittest")
load("@vendor//asserts", asserts="asserts")
load("@vendor//multidict", "CIMultiDict", "MultiDict")
load("@vgs//http/request", "VGSCIMultiDict", "VGSHttpRequest")
load("@vgs//http/response", "VGSHttpResponse")


def _headers():
    return VGSHttpResponse(b"x", headers={"X-A": "1", "Set-Cookie": "a=1"}, status_code=200).headers


def _repeated():
    return VGSCIMultiDict([("Set-Cookie", "a=1"), ("X-A", "1"), ("set-cookie", "b=2")])


def _test_json_dumps():
    asserts.assert_that(json.dumps(_headers())).is_equal_to('{"Set-Cookie":"a=1","X-A":"1"}')
    asserts.assert_that(json.dumps({"headers": _headers()})).is_equal_to(
        '{"headers":{"Set-Cookie":"a=1","X-A":"1"}}')
    asserts.assert_that(json.dumps(_repeated())).is_equal_to('{"Set-Cookie":"a=1,b=2","X-A":"1"}')
    asserts.assert_that(json.dumps(VGSCIMultiDict())).is_equal_to("{}")


def _test_dict_and_update():
    asserts.assert_that(dict(_headers())).is_equal_to({"X-A": "1", "Set-Cookie": "a=1"})
    asserts.assert_that(type(dict(_headers()))).is_equal_to("dict")
    asserts.assert_that(dict(_repeated())).is_equal_to({"Set-Cookie": "a=1,b=2", "X-A": "1"})
    d = {"X-B": "2"}
    d.update(_headers())
    asserts.assert_that(d).is_equal_to({"X-B": "2", "X-A": "1", "Set-Cookie": "a=1"})

    # a copy: changing it leaves the headers alone
    headers = _headers()
    copy = dict(headers)
    copy["X-A"] = "changed"
    asserts.assert_that(headers["X-A"]).is_equal_to("1")


def _test_equality():
    asserts.assert_that(_headers() == {"X-A": "1", "Set-Cookie": "a=1"}).is_true()
    asserts.assert_that({"X-A": "1", "Set-Cookie": "a=1"} == _headers()).is_true()
    asserts.assert_that(_headers() != {"X-A": "1"}).is_true()
    asserts.assert_that({"X-A": "1"} != _headers()).is_true()
    asserts.assert_that(_repeated() == {"Set-Cookie": "a=1,b=2", "X-A": "1"}).is_true()
    asserts.assert_that(VGSCIMultiDict() == {}).is_true()

    # inside lists, tuples and dicts too, and through __eq__ and the asserts
    asserts.assert_that([_headers()] == [{"X-A": "1", "Set-Cookie": "a=1"}]).is_true()
    asserts.assert_that([{"X-A": "1", "Set-Cookie": "a=1"}] == [_headers()]).is_true()
    asserts.assert_that((200, _headers()) == (200, {"X-A": "1", "Set-Cookie": "a=1"})).is_true()
    asserts.assert_that({"h": _headers()} == {"h": {"X-A": "1", "Set-Cookie": "a=1"}}).is_true()
    asserts.assert_that({"h": {"X-A": "1", "Set-Cookie": "a=1"}} == {"h": _headers()}).is_true()
    asserts.assert_that(operator.eq(_repeated(), {"Set-Cookie": "a=1,b=2", "X-A": "1"})).is_true()
    asserts.assert_that(_repeated().__eq__({"Set-Cookie": "a=1,b=2", "X-A": "1"})).is_true()
    asserts.assert_that(_repeated()).is_equal_to({"Set-Cookie": "a=1,b=2", "X-A": "1"})
    asserts.assert_that({"X-A": "1"} in [_headers(), {"X-A": "1"}]).is_true()
    asserts.assert_that(operator.eq({"Set-Cookie": "a=1,b=2", "X-A": "1"}, _repeated())).is_true()
    asserts.assert_that(operator.ne({"X-A": "1"}, _repeated())).is_true()

    # an instance that overrides __eq__ decides for itself, in either order
    headers = _headers()
    headers.__eq__ = lambda other: False
    asserts.assert_that(headers == {"X-A": "1", "Set-Cookie": "a=1"}).is_false()
    asserts.assert_that({"X-A": "1", "Set-Cookie": "a=1"} == headers).is_false()

    # between multidicts, == still compares their lines
    asserts.assert_that(_headers() == VGSCIMultiDict([("X-A", "1"), ("Set-Cookie", "a=1")])).is_true()
    asserts.assert_that(_repeated() == _headers()).is_false()


def _test_union():
    asserts.assert_that(_headers() | {"X-D": "4"}).is_equal_to(
        {"X-A": "1", "Set-Cookie": "a=1", "X-D": "4"})
    asserts.assert_that({"X-D": "4", "X-A": "0"} | _headers()).is_equal_to(
        {"X-D": "4", "X-A": "1", "Set-Cookie": "a=1"})
    asserts.assert_that(type(_headers() | {})).is_equal_to("dict")
    asserts.assert_that(_headers() | _repeated()).is_equal_to(
        {"X-A": "1", "Set-Cookie": "a=1,b=2"})

    # |= updates the dict in place
    d = {"X-D": "4"}
    alias = d
    d |= _headers()
    asserts.assert_that(alias).is_equal_to({"X-D": "4", "X-A": "1", "Set-Cookie": "a=1"})

    # and the headers in place, as dict.update did: a name it sets replaces all its lines
    r = VGSHttpResponse(b"x", headers={"X-A": "1"}, status_code=200)
    headers = r.headers
    headers |= {"x-a": "2", "X-B": "3"}
    asserts.assert_that(r.headers).is_equal_to({"x-a": "2", "X-B": "3"})
    asserts.assert_that(r.headers.getall("X-A")).is_equal_to(["2"])
    headers = _repeated()
    asserts.assert_that(operator.ior(headers, {"Set-Cookie": "c=3"})).is_equal_to({"X-A": "1", "Set-Cookie": "c=3"})
    asserts.assert_that(headers.getall("set-cookie")).is_equal_to(["c=3"])


def _test_values_that_are_not_strings():
    headers = VGSCIMultiDict([("X-N", 1), ("x-n", 2), ("X-B", b"b")])
    asserts.assert_that(dict(headers)).is_equal_to({"X-N": "1,2", "X-B": b"b"})

    # json.dumps encodes the dict form: default is called for what it holds, not for the headers
    seen = []

    def default(value):
        seen.append(type(value))
        return "bytes"

    asserts.assert_that(json.dumps(headers, default=default)).is_equal_to('{"X-B":"bytes","X-N":"1,2"}')
    asserts.assert_that(seen).is_equal_to(["bytes"])


def _test_request_header_items():
    r = VGSHttpRequest("https://example.test/", headers={})
    r.headers = {"Content-Length": "7", "Y": "2"}
    r.add_header("z-header", "3")
    r.add_unredirected_header("U", "1")
    asserts.assert_that(r.header_items()).is_equal_to(
        [("U", "1"), ("Content-Length", "7"), ("Y", "2"), ("z-header", "3")])

    r.headers = VGSCIMultiDict([("Set-Cookie", "a=1"), ("set-cookie", "b=2")])
    asserts.assert_that(r.header_items()).is_equal_to([("U", "1"), ("Set-Cookie", "a=1,b=2")])


def _test_other_multidicts_are_not_dicts():
    for md in [MultiDict([("A", "1")]), CIMultiDict([("A", "1")])]:
        asserts.assert_fails(lambda: json.dumps(md), "is not JSON serializable")
        asserts.assert_that(md == {"A": "1"}).is_false()
        asserts.assert_fails(lambda: md | {}, "unsupported binary operation")


def _suite():
    _suite = unittest.TestSuite()
    _suite.addTest(unittest.FunctionTestCase(_test_json_dumps))
    _suite.addTest(unittest.FunctionTestCase(_test_dict_and_update))
    _suite.addTest(unittest.FunctionTestCase(_test_equality))
    _suite.addTest(unittest.FunctionTestCase(_test_union))
    _suite.addTest(unittest.FunctionTestCase(_test_values_that_are_not_strings))
    _suite.addTest(unittest.FunctionTestCase(_test_request_header_items))
    _suite.addTest(unittest.FunctionTestCase(_test_other_multidicts_are_not_dicts))
    return _suite


_runner = unittest.TextTestRunner()
_runner.run(_suite())
