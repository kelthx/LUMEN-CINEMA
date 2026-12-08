import os
from file_executor import execute, parse_files

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
INPUT_FILE = os.path.join(SCRIPT_DIR, "paste_response.txt")
TARGET_FOLDER = os.path.join(SCRIPT_DIR, "src")

if not os.path.exists(INPUT_FILE):
    print(f"Input file not found: {INPUT_FILE}")
    exit(1)

with open(INPUT_FILE, "r", encoding="utf-8") as f:
    response = f.read()

matches = parse_files(response)
if not matches:
    print("No files found in response.")
    print("Raw response:", response)
    exit(1)

print(f"Target folder: {TARGET_FOLDER}")
print(f"Files to write ({len(matches)}):")
for path, _ in matches:
    print(f"  - {path.strip()}")

confirmation = input("Do you want to proceed with file creation/update? (y/n): ")
if confirmation.lower() != "y":
    print("File creation cancelled.")
    exit()

execute(response, base_path=TARGET_FOLDER)
