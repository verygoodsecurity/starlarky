load("@vendor//_multidict_core", CIMultiDict="CIMultiDict")
load("@stdlib//jmultidict", _multidict="jmultidict")


def VGSCIMultiDict(*args, **kwargs):
    """VGS specific CI MultiDict with support for duplicate case-insensitive keys.

    A name reads as its field value: every line of it joined with ",". json.dumps encodes it as an
    object of each name to its field value; str() lists the lines as {"key": repr(value), ...}.
    """
    return _multidict.new_http_headers(VGSCIMultiDict, "VGSCIMultiDict", args, kwargs)
