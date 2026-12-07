#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
红包雷达识别规则自检脚本（与 Android 端 RedPacketMatcher.kt 判定顺序一致）：
1) 先过群名过滤  2) 命中任一排除词 → 不提醒  3) 命中任一包含词 → 提醒

用法：python3 rule_tester.py
修改关键词后也可以先在这里试一遍，再改 App 里的规则。
"""
import re
import sys

# 与 AlertConfig.kt 中的默认值保持一致
DEFAULT_INCLUDE = "红包\n拼手气"
DEFAULT_EXCLUDE = "领取了\n抢到\n已领取\n已被领完\n手慢了\n已过期\n已退款\n红包详情"


def build_rules(raw: str):
    rules = []
    for line in raw.split("\n"):
        line = line.strip()
        if not line:
            continue
        try:
            rules.append(re.compile(line, re.IGNORECASE))
        except re.error:
            rules.append(re.compile(re.escape(line), re.IGNORECASE))
    return rules


def match(title: str, text: str, include: str, exclude: str, group_filter: str = ""):
    body = (title + "\n" + text).strip()
    if not body:
        return None
    if group_filter.strip():
        names = [n.strip() for n in re.split(r"[,，;；|\n]", group_filter) if n.strip()]
        if names and not any(n.lower() in body.lower() for n in names):
            return None
    if any(r.search(body) for r in build_rules(exclude)):
        return None
    for rule in build_rules(include):
        if rule.search(body):
            return rule.pattern
    return None


CASES = [
    # title, text, group_filter, 期望是否提醒
    ("家人群", "【微信红包】恭喜发财，大吉大利", "", True),
    ("家人群", "张三领取了你的红包", "", False),
    ("家人群", "拼手气红包", "", True),
    ("家人群", "李四: 抢到一个红包，手气最佳", "", False),
    ("家人群", "群公告：周六聚餐", "", False),
    ("家人群", "红包已被领完", "", False),
    ("家人群", "王五领取了你的拼手气红包", "", False),
    ("家人群", "[红包] 恭喜发财，大吉大利", "家人群", True),
    ("公司群", "[红包] 恭喜发财，大吉大利", "家人群", False),
    ("家人群", "红包", "家人群,公司群", True),
    ("家人群", "老板发了个红包，快去抢", "", True),
    ("家人群", "红包已过期，下次早点来", "", False),
]


def main() -> int:
    failed = 0
    print(f"{'标题':<8}{'消息内容':<34}{'群过滤':<12}{'结果':<8}{'期望':<8}")
    print("-" * 78)
    for title, text, group, expected in CASES:
        got = match(title, text, DEFAULT_INCLUDE, DEFAULT_EXCLUDE, group) is not None
        ok = got == expected
        if not ok:
            failed += 1
        print(f"{title:<8}{text:<34}{group or '-':<12}{'提醒' if got else '不提醒':<8}"
              f"{'提醒' if expected else '不提醒':<8}{'' if ok else '  ✗'}")
    print("-" * 78)
    print(f"共 {len(CASES)} 条用例，失败 {failed} 条")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
