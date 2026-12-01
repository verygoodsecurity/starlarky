"""
Small set of shims that when imported by any larky file makes it valid python
 that can be imported and unit tested.

Only the necessary functions used by larky have been shimmed.

This technically would allow code that is not valid Larky/Starlark, but that is
covered by the other tests that exercise this within Larky.

"""
import os
import base64
import dataclasses
import hashlib
import importlib
import json
import sys
from abc import ABC
from importlib.util import spec_from_loader, module_from_spec
from importlib.machinery import SourceFileLoader


# helper to create class with attribute on the fly
def create_cls(cls_name, attr_dict, bases=(ABC,)):              # noqa: D103
    for name, attr in attr_dict.items():
        attr.__set_name__(None, name)
    ns = {'__module__': __name__}
    ns.update(attr_dict)
    return type(str(cls_name), bases, ns)



# Shared Starlark/Python files must have a .bzl suffix for Starlark import, so
# we are forced to do this workaround.
def load_module(name, path):
    """
    # Modules
    envoy_repository_locations = load_module(
        'envoy_repository_locations', 'bazel/repository_locations.bzl')
    repository_locations_utils = load_module(
        'repository_locations_utils', os.path.join(api_path, 'bazel/repository_locations_utils.bzl'))
    api_repository_locations = load_module(
        'api_repository_locations', os.path.join(api_path, 'bazel/repository_locations.bzl'))

    """
    spec = spec_from_loader(name, SourceFileLoader(name, path))
    module = module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


# (old, new) text substitutions applied to a file before load() executes it
replacements = ()


def preprocess_input_text(text):
    result = text
    for replacement in replacements:
        result = result.replace(replacement[0], replacement[1])
    return result


bazel_package_dir = "."
bazel_workspace_dir = "."


def load(filename, *symbols, **aliases):
    """
    Starlark's load(): binds each requested symbol in the caller's globals,
    load("@stdlib//json", "json") or load("@vendor//Crypto/Hash/HMAC", h="HMAC").

    A "@repo//a/b" label imports the Python module a.b (Larky's stdlib and
    vendor modules port Python's: @stdlib//json is json, @vendor//Crypto/...
    is pycryptodome). A Larky module exports a struct named after itself,
    which is the Python module; any other symbol is the module's attribute.
    Other labels name a file, which runs in a copy of this module's globals,
    as a Starlark file runs in its own module: its other names stay out of
    this module and of later loads.
    """
    if filename.startswith('@'):
        path = filename[1:].split('//', 1)[-1]
        module = importlib.import_module(path.replace('/', '.'))
        namespace = dict(vars(module), **{path.rsplit('/', 1)[-1]: module})
    else:
        if filename.startswith(':'):
            filename = os.path.join(bazel_package_dir, filename[1:])
        elif filename.startswith('//'):
            split = filename[2:].split(':')
            filename = os.path.join(bazel_workspace_dir, split[0], split[1])

        with open(filename) as f:
            src_file_content = f.read()
        processed_file_content = preprocess_input_text(src_file_content)
        shim = globals()
        file_globals = dict(shim)
        exec(processed_file_content, file_globals)
        # only what the file defined (or loaded) can be loaded from it, not the shim's own names
        namespace = {k: v for k, v in file_globals.items() if k not in shim or shim[k] is not v}

    caller = sys._getframe(1).f_globals
    for local, symbol in [(s, s) for s in symbols] + list(aliases.items()):
        if symbol not in namespace:
            raise ImportError(f"file '{filename}' does not contain symbol '{symbol}'")
        caller[local] = namespace[symbol]


def __dataclass_eq(left, right):
    if not dataclasses.is_dataclass(right):
        return False
    return dataclasses.asdict(left) == dataclasses.asdict(right)


def __struct_to_json(s):
    return json.dumps(dataclasses.asdict(s))


def struct(**kwargs):
    cls = dataclasses.make_dataclass(
        "struct",
        [(k, type(v)) for k, v in kwargs.items()],
        namespace={"__eq__": __dataclass_eq, "to_json": __struct_to_json},
    )
    return cls(**kwargs)


class Fail(Exception):
    pass


def fail(msg, attr=None):
    if attr:  # pragma: no cover
        msg = f"{attr}: {msg}"
    raise Fail(msg)


class target_utils(object):
    @staticmethod
    def parse_target(target):
        if target.count(":") != 1:
            fail(f'rule name must contain exactly one ":" "{target}"')

        repo_base_path, name = target.split(":")
        if not repo_base_path:
            return (None, None, name)

        if repo_base_path.count("//") != 1:
            fail(
                'absolute rule name must contain one "//" '
                f'before ":": "{target}"'
            )

        repo, base_path = repo_base_path.split("//", 1)

        return (repo, base_path, name)


class structs(object):
    @staticmethod
    def is_struct(x):
        return dataclasses.is_dataclass(x)

    @staticmethod
    def to_dict(x):
        return dataclasses.asdict(x)


class types(object):
    @staticmethod
    def is_bool(x):
        return type(x) == bool

    @staticmethod
    def is_int(x):
        return type(x) == int

    @staticmethod
    def is_string(x):
        return type(x) == str

    @staticmethod
    def is_dict(x):
        return type(x) == dict

    @staticmethod
    def is_list(x):
        return type(x) == list

    @staticmethod
    def is_tuple(x):
        return type(x) == tuple
