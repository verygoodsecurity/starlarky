"""HTTP headers (VGSCIMultiDict) read a name as its field value, and json.dumps encodes them.

Headers keep each line, so a response can carry two Set-Cookie lines. Reading one name, as h[name],
get or pop, gives its field value: several lines of a name combined with "," (RFC 9110, section
5.3), as the dict that response headers were before held it. setdefault reads it too, and a
request's get_header and remove_header, which use get and pop. h[name] = value replaces every line of
the name, so reading and writing a name back keeps every value. getone, getall and the views still
see the lines. json.dumps encodes headers as an object of each name's field value.
"""
load("@stdlib//json", "json")
load("@stdlib//unittest", unittest="unittest")
load("@vendor//asserts", asserts="asserts")
load("@vendor//multidict", "CIMultiDict", "MultiDict")
load("@vgs//http/request", "VGSCIMultiDict", "VGSHttpRequest")
load("@vgs//http/response", "VGSHttpResponse")


def _cache_control():
    headers = VGSHttpResponse(b"x", headers={}, status_code=200).headers
    headers.add("Cache-Control", "no-cache")
    headers.add("Content-Type", "text/html")
    headers.add("cache-control", "no-store")
    return headers


def _test_a_name_reads_as_its_field_value():
    headers = _cache_control()
    asserts.assert_that(headers["Cache-Control"]).is_equal_to("no-cache,no-store")
    asserts.assert_that(headers["CACHE-CONTROL"]).is_equal_to("no-cache,no-store")
    asserts.assert_that(headers.get("cache-control")).is_equal_to("no-cache,no-store")
    asserts.assert_that("no-store" in headers["Cache-Control"]).is_true()
    asserts.assert_that(headers["Content-Type"]).is_equal_to("text/html")
    asserts.assert_that(headers.get("X-Missing")).is_none()
    asserts.assert_that(headers.get("X-Missing", "d")).is_equal_to("d")
    asserts.assert_fails(lambda: headers["X-Missing"], ".*KeyError.*")


def _test_read_and_write_back_keeps_every_value():
    # a script that adds a directive: no directive of the upstream's lines is lost
    headers = _cache_control()
    headers["Cache-Control"] = headers["Cache-Control"] + ", private"
    asserts.assert_that(headers.getall("Cache-Control")).is_equal_to(["no-cache,no-store, private"])
    asserts.assert_that(list(headers.items())).is_equal_to(
        [("Cache-Control", "no-cache,no-store, private"), ("Content-Type", "text/html")])


def _test_empty_values_keep_their_place():
    # a separator between every two lines, wherever the empty values are
    cases = [
        ([""], ""),
        (["", "v"], ",v"),
        (["", "", "v"], ",,v"),
        (["a", "", "b"], "a,,b"),
        (["a", "", ""], "a,,"),
        (["", ""], ","),
        (["", 1], ",1"),
    ]
    for values, field in cases:
        headers = VGSCIMultiDict([("X-A", v) for v in values])
        asserts.assert_that(headers["x-a"]).is_equal_to(field)
        asserts.assert_that(headers.get("X-A")).is_equal_to(field)
        asserts.assert_that(headers.setdefault("X-A", "unused")).is_equal_to(field)
        asserts.assert_that(json.dumps(headers)).is_equal_to(json.dumps({"X-A": field}))
        asserts.assert_that(headers.pop("X-A")).is_equal_to(field)


def _test_equality_with_other_multidicts_is_symmetric():
    # across classes, a multidict compares each line with the other's first value of the name (as
    # before, and as Python's multidict does), in either order: headers' field value does not enter
    for lines, other_lines, equal in [
        ([("X-A", "v"), ("X-A", "v")], [("X-A", "v"), ("X-A", "v")], True),
        ([("X-A", "v"), ("x-a", "w")], [("X-A", "v"), ("x-a", "w")], False),
        # equal only if headers' field value "v,w" were compared
        ([("X-A", "v"), ("X-A", "w")], [("X-A", "v,w"), ("x-a", "v,w")], False),
    ]:
        headers = VGSCIMultiDict(lines)
        plain = CIMultiDict(other_lines)
        asserts.assert_that(headers == plain).is_equal_to(equal)
        asserts.assert_that(plain == headers).is_equal_to(equal)
        asserts.assert_that(headers != plain).is_equal_to(not equal)
        asserts.assert_that(plain != headers).is_equal_to(not equal)

    # a get set on the instance is still what the other side calls
    headers = VGSCIMultiDict([("X-A", "v"), ("X-A", "w")])
    headers.get = lambda key, default = None: "v,w"
    asserts.assert_that(CIMultiDict([("X-A", "v,w"), ("x-a", "v,w")]) == headers).is_true()


def _test_setdefault_reads_the_field_value():
    headers = _cache_control()
    asserts.assert_that(headers.setdefault("Cache-Control", "private")).is_equal_to("no-cache,no-store")
    asserts.assert_that(headers.getall("Cache-Control")).is_equal_to(["no-cache", "no-store"])
    asserts.assert_that(headers.setdefault("X-New", "v")).is_equal_to("v")
    asserts.assert_that(headers.getall("X-New")).is_equal_to(["v"])


def _test_request_header_helpers():
    request = VGSHttpRequest("http://example.com/p", data=b"", headers={}, method="POST")
    request.headers.add("Accept", "text/html")
    request.headers.add("accept", "application/json")
    asserts.assert_that(request.get_header("Accept")).is_equal_to("text/html,application/json")
    request.remove_header("Accept")
    asserts.assert_that("Accept" in request.headers).is_false()


def _test_pop_removes_every_line():
    headers = _cache_control()
    asserts.assert_that(headers.pop("Cache-Control")).is_equal_to("no-cache,no-store")
    asserts.assert_that("Cache-Control" in headers).is_false()
    asserts.assert_that(headers.pop("Cache-Control", "gone")).is_equal_to("gone")
    asserts.assert_fails(lambda: headers.pop("Cache-Control"), ".*KeyError.*")


def _test_lines_are_still_lines():
    headers = _cache_control()
    asserts.assert_that(headers.getone("Cache-Control")).is_equal_to("no-cache")
    asserts.assert_that(headers.getall("Cache-Control")).is_equal_to(["no-cache", "no-store"])
    asserts.assert_that(len(headers)).is_equal_to(3)
    asserts.assert_that(list(headers.keys())).is_equal_to(["Cache-Control", "Content-Type", "cache-control"])
    asserts.assert_that(headers.popone("Cache-Control")).is_equal_to("no-cache")
    asserts.assert_that(headers["Cache-Control"]).is_equal_to("no-store")


def _test_json_dumps():
    asserts.assert_that(json.dumps(_cache_control())).is_equal_to(
        '{"Cache-Control":"no-cache,no-store","Content-Type":"text/html"}')
    asserts.assert_that(json.dumps({"headers": _cache_control()})).is_equal_to(
        '{"headers":{"Cache-Control":"no-cache,no-store","Content-Type":"text/html"}}')
    single = VGSHttpResponse(b"x", headers={"X-A": "1", "Set-Cookie": "a=1"}, status_code=200).headers
    asserts.assert_that(json.dumps(single)).is_equal_to('{"Set-Cookie":"a=1","X-A":"1"}')
    asserts.assert_that(json.dumps(VGSCIMultiDict())).is_equal_to("{}")


def _test_headers_are_still_a_multidict():
    # only reading one name and json changed: headers are not a dict
    headers = VGSHttpResponse(b"x", headers={"X-A": "1"}, status_code=200).headers
    asserts.assert_that(type(headers)).is_equal_to("VGSCIMultiDict")
    asserts.assert_that(headers == {"X-A": "1"}).is_false()


def _test_other_multidicts_are_unchanged():
    for cls in (MultiDict, CIMultiDict):
        md = cls([("A", "1"), ("A", "2")])
        asserts.assert_that(md["A"]).is_equal_to("1")
        asserts.assert_that(md.get("A")).is_equal_to("1")
        asserts.assert_that(md.pop("A")).is_equal_to("1")
        asserts.assert_that(md.getall("A")).is_equal_to(["2"])
        asserts.assert_fails(lambda: json.dumps(cls([("A", "1")])), ".*not JSON serializable.*")


def _suite():
    _suite = unittest.TestSuite()
    _suite.addTest(unittest.FunctionTestCase(_test_a_name_reads_as_its_field_value))
    _suite.addTest(unittest.FunctionTestCase(_test_read_and_write_back_keeps_every_value))
    _suite.addTest(unittest.FunctionTestCase(_test_empty_values_keep_their_place))
    _suite.addTest(unittest.FunctionTestCase(_test_equality_with_other_multidicts_is_symmetric))
    _suite.addTest(unittest.FunctionTestCase(_test_setdefault_reads_the_field_value))
    _suite.addTest(unittest.FunctionTestCase(_test_request_header_helpers))
    _suite.addTest(unittest.FunctionTestCase(_test_pop_removes_every_line))
    _suite.addTest(unittest.FunctionTestCase(_test_lines_are_still_lines))
    _suite.addTest(unittest.FunctionTestCase(_test_json_dumps))
    _suite.addTest(unittest.FunctionTestCase(_test_headers_are_still_a_multidict))
    _suite.addTest(unittest.FunctionTestCase(_test_other_multidicts_are_unchanged))
    return _suite


_runner = unittest.TextTestRunner()
_runner.run(_suite())
