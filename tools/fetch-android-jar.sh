#!/data/data/com.termux/files/usr/bin/bash
# 下载编译所需的 android.jar（API 28，Google 官方源）
set -e
cd "$(dirname "$0")"
if [ -f android.jar ]; then
  echo "android.jar 已存在"
  exit 0
fi
curl -L -o platform-28.zip https://dl.google.com/android/repository/platform-28_r06.zip
unzip -o -j platform-28.zip '*/android.jar' -d .
rm -f platform-28.zip
echo "完成: tools/android.jar"
