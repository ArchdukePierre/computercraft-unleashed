def load(key):
    data = {"a": 1}
    try:
        return data[key]
    except KeyError:
        raise ValueError(f"missing {key}")


load("b")
