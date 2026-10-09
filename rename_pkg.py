import os
import shutil

old_pkg = "com.github.jimmy90109.livestatus"
new_pkg = "com.github.jimchang3481.livestatus.bus"

# 1. Update build.gradle
build_gradle = "app/build.gradle"
with open(build_gradle, 'r', encoding='utf-8') as f:
    bg_content = f.read()
bg_content = bg_content.replace(old_pkg, new_pkg)
with open(build_gradle, 'w', encoding='utf-8') as f:
    f.write(bg_content)

# 2. Delete NotificationDebugPayloadStore.kt
store_file = "app/src/main/java/com/github/jimmy90109/livestatus/NotificationDebugPayloadStore.kt"
if os.path.exists(store_file):
    os.remove(store_file)

# 3. Find all files to replace package name
for root, dirs, files in os.walk('app/src'):
    for file in files:
        if file.endswith(('.kt', '.xml')):
            filepath = os.path.join(root, file)
            with open(filepath, 'r', encoding='utf-8') as f:
                content = f.read()
            if old_pkg in content:
                content = content.replace(old_pkg, new_pkg)
                with open(filepath, 'w', encoding='utf-8') as f:
                    f.write(content)

# 4. Move folders
def move_source_dir(base_src_path):
    old_dir = os.path.join(base_src_path, "java/com/github/jimmy90109/livestatus")
    new_dir = os.path.join(base_src_path, "java/com/github/jimchang3481/livestatus/bus")

    if os.path.exists(old_dir):
        os.makedirs(new_dir, exist_ok=True)
        # Move all contents
        for item in os.listdir(old_dir):
            shutil.move(os.path.join(old_dir, item), os.path.join(new_dir, item))
        # Remove old directories if empty
        try:
            os.rmdir(old_dir)
            os.rmdir(os.path.join(base_src_path, "java/com/github/jimmy90109"))
        except OSError:
            pass

move_source_dir('app/src/main')
move_source_dir('app/src/test')
move_source_dir('app/src/androidTest')

# 5. Clean up unused drawables
drawable_dir = 'app/src/main/res/drawable'
keep_drawables = ['ic_directions_bus.xml', 'ic_bus_silhouette.xml', 'ic_launcher_background.xml', 'ic_launcher_foreground.xml', 'ic_launcher.xml', 'ic_launcher_round.xml']
if os.path.exists(drawable_dir):
    for item in os.listdir(drawable_dir):
        if item.endswith('.xml') and item not in keep_drawables and not item.startswith('ic_launcher'):
            os.remove(os.path.join(drawable_dir, item))

mipmap_dir = 'app/src/main/res/mipmap-anydpi-v26'
if os.path.exists(mipmap_dir):
    for item in os.listdir(mipmap_dir):
        if item.endswith('.xml') and not item.startswith('ic_launcher'):
            os.remove(os.path.join(mipmap_dir, item))
