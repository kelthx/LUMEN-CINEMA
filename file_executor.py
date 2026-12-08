import os
import re


def parse_files(response: str):
    """Extract (relative_path, content) pairs from FILE/CONTENT/END blocks."""
    pattern = r"^FILE:\s*(.+?)\r?\nCONTENT:\r?\n(.*?)\r?\nEND(?=\r?\n|$)"
    return re.findall(pattern, response, re.DOTALL | re.MULTILINE)


def _resolve_target_path(base_abs: str, raw_path: str) -> str:
    """Normalize a parsed file path and ensure it stays within base_abs."""
    clean_path = raw_path.strip().replace("\\", os.sep).replace("/", os.sep)
    clean_path = os.path.normpath(clean_path).lstrip(os.sep)

    # Avoid duplicating src/ if the response includes the src prefix while base_path is src
    if os.path.basename(base_abs).lower() == "src":
        src_prefix = f"src{os.sep}"
        if clean_path.lower().startswith(src_prefix):
            clean_path = clean_path[len(src_prefix):]

    full_path = os.path.abspath(os.path.join(base_abs, clean_path))
    if os.path.commonpath([base_abs, full_path]) != base_abs:
        raise ValueError(f"Unsafe file path outside base directory: {raw_path!r}")
    return full_path


def execute(response: str, base_path: str = "."):
    matches = parse_files(response)

    if not matches:
        print("No files found in response.")
        print("Raw response:", response)
        return

    base_abs = os.path.abspath(base_path)

    for path, content in matches:
        full_path = _resolve_target_path(base_abs, path)
        parent_dir = os.path.dirname(full_path)
        if parent_dir:
            os.makedirs(parent_dir, exist_ok=True)
        existed = os.path.exists(full_path)
        with open(full_path, "w", encoding="utf-8") as f:
            f.write(content.strip())
        action = "Updated" if existed else "Created"
        print(f"{action}: {full_path}")
