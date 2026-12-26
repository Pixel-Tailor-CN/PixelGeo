#!/usr/bin/env python3
"""
Build compact WGS-84 offline reverse-geocoding binary datasets for Pixel Geo (KMP commonMain).

Outputs:
  1. cn_counties.bin   - China county/district polygons (native WGS-84, Douglas-Peucker simplified,
                         quantized 1e-4 deg, ZigZag varint deltas).
                         Source: AreaCity-JsSpider-StatsGov (MIT License).
  2. global_cities.bin - Worldwide cities (population >= 15,000, native WGS-84, EN + ZH names).
                         Source: GeoNames cities15000 / admin1CodesASCII / countryInfo (CC-BY 4.0).

Usage:
  python tools/build_offline_geo.py --input-dir <raw_data_dir> --output-dir composeApp/src/commonMain/composeResources/files
"""

import argparse
import csv
import math
import os
import re
import struct
import zlib
from pathlib import Path

csv.field_size_limit(100_000_000)

PI = math.pi
A = 6378245.0
EE = 0.00669342162296594323

# ISO 3166-1 alpha-2 -> Simplified Chinese country/region display names
COUNTRY_ZH = {
    "AD": "安道尔", "AE": "阿联酋", "AF": "阿富汗", "AG": "安提瓜和巴布达", "AI": "安圭拉",
    "AL": "阿尔巴尼亚", "AM": "亚美尼亚", "AO": "安哥拉", "AQ": "南极洲", "AR": "阿根廷",
    "AS": "美属萨摩亚", "AT": "奥地利", "AU": "澳大利亚", "AW": "阿鲁巴", "AX": "奥兰群岛",
    "AZ": "阿塞拜疆", "BA": "波黑", "BB": "巴巴多斯", "BD": "孟加拉国", "BE": "比利时",
    "BF": "布基纳法索", "BG": "保加利亚", "BH": "巴林", "BI": "布隆迪", "BJ": "贝宁",
    "BL": "圣巴泰勒米", "BM": "百慕大", "BN": "文莱", "BO": "玻利维亚", "BQ": "荷属加勒比区",
    "BR": "巴西", "BS": "巴哈马", "BT": "不丹", "BW": "博茨瓦纳", "BY": "白俄罗斯",
    "BZ": "伯利兹", "CA": "加拿大", "CC": "科科斯群岛", "CD": "刚果(金)", "CF": "中非",
    "CG": "刚果(布)", "CH": "瑞士", "CI": "科特迪瓦", "CK": "库克群岛", "CL": "智利",
    "CM": "喀麦隆", "CN": "中国", "CO": "哥伦比亚", "CR": "哥斯达黎加", "CU": "古巴",
    "CV": "佛得角", "CW": "库拉索", "CX": "圣诞岛", "CY": "塞浦路斯", "CZ": "捷克",
    "DE": "德国", "DJ": "吉布提", "DK": "丹麦", "DM": "多米尼克", "DO": "多米尼加",
    "DZ": "阿尔及利亚", "EC": "厄瓜多尔", "EE": "爱沙尼亚", "EG": "埃及", "EH": "西撒哈拉",
    "ER": "厄立特里亚", "ES": "西班牙", "ET": "埃塞俄比亚", "FI": "芬兰", "FJ": "斐济",
    "FK": "福克兰群岛", "FM": "密克罗尼西亚", "FO": "法罗群岛", "FR": "法国", "GA": "加蓬",
    "GB": "英国", "GD": "格林纳达", "GE": "格鲁吉亚", "GF": "法属圭亚那", "GG": "根西岛",
    "GH": "加纳", "GI": "直布罗陀", "GL": "格陵兰", "GM": "冈比亚", "GN": "几内亚",
    "GP": "瓜德罗普", "GQ": "赤道几内亚", "GR": "希腊", "GT": "危地马拉", "GU": "关岛",
    "GW": "几内亚比绍", "GY": "圭亚那", "HK": "中国香港", "HN": "洪都拉斯", "HR": "克罗地亚",
    "HT": "海地", "HU": "匈牙利", "ID": "印度尼西亚", "IE": "爱尔兰", "IL": "以色列",
    "IM": "马恩岛", "IN": "印度", "IQ": "伊拉克", "IR": "伊朗", "IS": "冰岛",
    "IT": "意大利", "JE": "泽西岛", "JM": "牙买加", "JO": "约旦", "JP": "日本",
    "KE": "肯尼亚", "KG": "吉尔吉斯斯坦", "KH": "柬埔寨", "KI": "基里巴斯", "KM": "科摩罗",
    "KN": "圣基茨和尼维斯", "KP": "朝鲜", "KR": "韩国", "KW": "科威特", "KY": "开曼群岛",
    "KZ": "哈萨克斯坦", "LA": "老挝", "LB": "黎巴嫩", "LC": "圣卢西亚", "LI": "列支敦士登",
    "LK": "斯里兰卡", "LR": "利比里亚", "LS": "莱索托", "LT": "立陶宛", "LU": "卢森堡",
    "LV": "拉脱维亚", "LY": "利比亚", "MA": "摩洛哥", "MC": "摩纳哥", "MD": "摩尔多瓦",
    "ME": "黑山", "MF": "法属圣马丁", "MG": "马达加斯加", "MH": "马绍尔群岛", "MK": "北马其顿",
    "ML": "马里", "MM": "缅甸", "MN": "蒙古", "MO": "中国澳门", "MP": "北马里亚纳群岛",
    "MQ": "马提尼克", "MR": "毛里塔尼亚", "MS": "蒙特塞拉特", "MT": "马耳他", "MU": "毛里求斯",
    "MV": "马尔代夫", "MW": "马拉维", "MX": "墨西哥", "MY": "马来西亚", "MZ": "莫桑比克",
    "NA": "纳米比亚", "NC": "新喀里多尼亚", "NE": "尼日尔", "NF": "诺福克岛", "NG": "尼日利亚",
    "NI": "尼加拉瓜", "NL": "荷兰", "NO": "挪威", "NP": "尼泊尔", "NR": "瑙鲁",
    "NU": "纽埃", "NZ": "新西兰", "OM": "阿曼", "PA": "巴拿马", "PE": "秘鲁",
    "PF": "法属波利尼西亚", "PG": "巴布亚新几内亚", "PH": "菲律宾", "PK": "巴基斯坦", "PL": "波兰",
    "PM": "圣皮埃尔和密克隆", "PR": "波多黎各", "PS": "巴勒斯坦", "PT": "葡萄牙", "PW": "帕劳",
    "PY": "巴拉圭", "QA": "卡塔尔", "RE": "留尼汪", "RO": "罗马尼亚", "RS": "塞尔维亚",
    "RU": "俄罗斯", "RW": "卢旺达", "SA": "沙特阿拉伯", "SB": "所罗门群岛", "SC": "塞舌尔",
    "SD": "苏丹", "SE": "瑞典", "SG": "新加坡", "SH": "圣赫勒拿", "SI": "斯洛文尼亚",
    "SJ": "斯瓦尔巴", "SK": "斯洛伐克", "SL": "塞拉利昂", "SM": "圣马力诺", "SN": "塞内加尔",
    "SO": "索马里", "SR": "苏里南", "SS": "南苏丹", "ST": "圣多美和普林西比", "SV": "萨尔瓦多",
    "SX": "荷属圣马丁", "SY": "叙利亚", "SZ": "斯威士兰", "TC": "特克斯和凯科斯群岛", "TD": "乍得",
    "TG": "多哥", "TH": "泰国", "TJ": "塔吉克斯坦", "TK": "托克劳", "TL": "东帝汶",
    "TM": "土库曼斯坦", "TN": "突尼斯", "TO": "汤加", "TR": "土耳其", "TT": "特立尼达和多巴哥",
    "TV": "图瓦卢", "TW": "中国台湾", "TZ": "坦桑尼亚", "UA": "乌克兰", "UG": "乌干达",
    "US": "美国", "UY": "乌拉圭", "UZ": "乌兹别克斯坦", "VA": "梵蒂冈", "VC": "圣文森特和格林纳丁斯",
    "VE": "委内瑞拉", "VG": "英属维尔京群岛", "VI": "美属维尔京群岛", "VN": "越南", "VU": "瓦努阿图",
    "WF": "瓦利斯和富图纳", "WS": "萨摩亚", "XK": "科索沃", "YE": "也门", "YT": "马约特",
    "ZA": "南非", "ZM": "赞比亚", "ZW": "津巴布韦",
}

# Common Traditional -> Simplified character normalization for GeoNames CJK alternate names
TRAD_TO_SIMP = str.maketrans({
    "臺": "台", "灣": "湾", "紐": "纽", "約": "约", "倫": "伦", "東": "东", "舊": "旧",
    "庫": "库", "諾": "诺", "聖": "圣", "羅": "罗", "馬": "马", "薩": "萨", "亞": "亚",
    "歐": "欧", "國": "国", "島": "岛", "爾": "尔", "蘭": "兰", "頓": "顿", "漢": "汉",
    "達": "达", "蘇": "苏", "維": "维", "華": "华", "廣": "广", "門": "门", "區": "区",
    "縣": "县", "鎮": "镇", "鄉": "乡", "開": "开", "關": "关", "頭": "头", "橋": "桥",
    "濱": "滨", "澤": "泽", "長": "长", "陽": "阳", "陰": "阴", "寧": "宁", "慶": "庆",
    "豐": "丰", "寶": "宝", "雲": "云", "龍": "龙", "鳳": "凤", "義": "义", "興": "兴",
    "連": "连", "運": "运", "邊": "边", "鐵": "铁", "銅": "铜", "銀": "银", "錦": "锦",
    "鶴": "鹤", "鳥": "鸟", "魯": "鲁", "齊": "齐", "麗": "丽", "麥": "麦", "黃": "黄",
    "黑": "黑", "萬": "万", "億": "亿", "會": "会", "來": "来", "雙": "双", "發": "发",
    "變": "变", "風": "风", "飛": "飞", "馬": "马", "魚": "鱼", "鳥": "鸟", "點": "点",
    "場": "场", "園": "园", "圖": "图", "壓": "压", "壘": "垒", "塊": "块", "壞": "坏",
    "學": "学", "實": "实", "審": "审", "寫": "写", "寬": "宽", "對": "对", "導": "导",
    "層": "层", "岡": "冈", "嶺": "岭", "嶽": "岳", "峽": "峡", "嵐": "岚", "巖": "岩",
    "幣": "币", "師": "师", "帳": "账", "帶": "带", "幹": "干", "莊": "庄", "廟": "庙",
    "廠": "厂", "廳": "厅", "張": "张", "強": "强", "歸": "归", "當": "当", "錄": "录",
    "徑": "径", "從": "从", "復": "复", "徵": "征", "德": "德", "應": "应", "懷": "怀",
    "愛": "爱", "憲": "宪", "戰": "战", "戶": "户", "揚": "扬", "換": "换", "損": "损",
    "擁": "拥", "擴": "扩", "攝": "摄", "數": "数", "斷": "断", "時": "时", "晉": "晋",
    "曉": "晓", "書": "书", "術": "术", "機": "机", "殺": "杀", "雜": "杂", "權": "权",
    "條": "条", "來": "来", "楊": "杨", "傑": "杰", "極": "极", "構": "构", "槍": "枪",
    "樂": "乐", "樓": "楼", "標": "标", "樹": "树", "橋": "桥", "檢": "检", "櫻": "樱",
    "歡": "欢", "歲": "岁", "歷": "历", "歸": "归", "殘": "残", "氣": "气", "氫": "氢",
    "溫": "温", "溝": "沟", "溪": "溪", "滄": "沧", "滅": "灭", "滌": "涤", "滿": "满",
    "漁": "渔", "漢": "汉", "潔": "洁", "潛": "潜", "潭": "潭", "潮": "潮", "澤": "泽",
    "澳": "澳", "激": "激", "濃": "浓", "濟": "济", "濤": "涛", "濱": "滨", "灘": "滩",
    "灣": "湾", "靈": "灵", "熱": "热", "營": "营", "燈": "灯", "爐": "炉", "爭": "争",
    "爾": "尔", "牆": "墙", "獨": "独", "獵": "猎", "獅": "狮", "獄": "狱", "獸": "兽",
    "獻": "献", "瑪": "玛", "環": "环", "現": "现", "瓊": "琼", "產": "产", "畝": "亩",
    "畢": "毕", "畫": "画", "異": "异", "當": "当", "疊": "叠", "療": "疗", "發": "发",
    "皺": "皱", "蓋": "盖", "盤": "盘", "盧": "卢", "眾": "众", "確": "确", "碼": "码",
    "磚": "砖", "礦": "矿", "禮": "礼", "禱": "祷", "禍": "祸", "禎": "祯", "福": "福",
    "禪": "禅", "離": "离", "種": "种", "稱": "称", "積": "积", "穩": "稳", "穀": "谷",
    "窮": "穷", "窯": "窑", "競": "竞", "筆": "笔", "築": "筑", "篩": "筛", "節": "节",
    "範": "范", "籌": "筹", "簡": "简", "糧": "粮", "紅": "红", "約": "约", "級": "级",
    "紀": "纪", "緯": "纬", "純": "纯", "納": "纳", "紛": "纷", "紙": "纸", "紐": "纽",
    "線": "线", "練": "练", "組": "组", "紳": "绅", "細": "细", "織": "织", "終": "终",
    "經": "经", "結": "结", "給": "给", "統": "统", "絲": "丝", "維": "维", "綿": "绵",
    "綠": "绿", "緊": "紧", "總": "总", "績": "绩", "繁": "繁", "縫": "缝", "縮": "缩",
    "縱": "纵", "續": "续", "羅": "罗", "罰": "罚", "署": "署", "義": "义", "習": "习",
    "聯": "联", "聲": "声", "職": "职", "聽": "听", "肅": "肃", "勝": "胜", "騰": "腾",
    "臨": "临", "舉": "举", "興": "兴", "舊": "旧", "艦": "舰", "艷": "艳", "藝": "艺",
    "蘇": "苏", "莊": "庄", "華": "华", "萊": "莱", "萬": "万", "落": "落", "葉": "叶",
    "著": "著", "葛": "葛", "葡": "葡", "董": "董", "蒙": "蒙", "藍": "蓝", "薩": "萨",
    "藏": "藏", "藥": "药", "蘆": "芦", "蘭": "兰", "處": "处", "號": "号", "衛": "卫",
    "衝": "冲", "補": "补", "裝": "装", "裏": "里", "製": "制", "複": "复", "襲": "袭",
    "見": "见", "規": "规", "視": "视", "覽": "览", "覺": "觉", "觀": "观", "計": "计",
    "訂": "订", "認": "认", "討": "讨", "讓": "让", "訓": "训", "議": "议", "訊": "讯",
    "記": "记", "講": "讲", "許": "许", "論": "论", "設": "设", "訪": "访", "證": "证",
    "評": "评", "詞": "词", "試": "试", "詩": "诗", "誠": "诚", "話": "话", "詳": "详",
    "語": "语", "誤": "误", "說": "说", "課": "课", "調": "调", "談": "谈", "請": "请",
    "諾": "诺", "讀": "读", "變": "变", "讓": "让", "讚": "赞", "谷": "谷", "豐": "丰",
    "象": "象", "貝": "贝", "貞": "贞", "負": "负", "貢": "贡", "財": "财", "責": "责",
    "賢": "贤", "敗": "败", "貨": "货", "質": "质", "貧": "贫", "購": "购", "貯": "贮",
    "貫": "贯", "貳": "贰", "貴": "贵", "費": "费", "貼": "贴", "貿": "贸", "賀": "贺",
    "資": "资", "賈": "贾", "賦": "赋", "賞": "赏", "賜": "赐", "賠": "赔", "賴": "赖",
    "賺": "赚", "賽": "赛", "贊": "赞", "贈": "赠", "贏": "赢", "趕": "赶", "趙": "赵",
    "趨": "趋", "躍": "跃", "車": "车", "軌": "轨", "軍": "军", "軒": "轩", "軟": "软",
    "轉": "转", "輪": "轮", "轟": "轰", "輕": "轻", "載": "载", "較": "较", "輔": "辅",
    "輝": "辉", "輩": "辈", "輯": "辑", "輸": "输", "轄": "辖", "辭": "辞", "農": "农",
    "邊": "边", "遼": "辽", "達": "达", "遷": "迁", "過": "过", "邁": "迈", "迎": "迎",
    "運": "运", "近": "近", "還": "还", "這": "这", "進": "进", "遠": "远", "違": "违",
    "連": "连", "遲": "迟", "適": "适", "選": "选", "遜": "逊", "遺": "遗", "遙": "遥",
    "鄧": "邓", "鄭": "郑", "鄰": "邻", "醫": "医", "釋": "释", "里": "里", "重": "重",
    "野": "野", "量": "量", "金": "金", "針": "针", "釘": "钉", "釣": "钓", "鈴": "铃",
    "鐵": "铁", "鉛": "铅", "銅": "铜", "銀": "银", "銷": "销", "鎖": "锁", "鋒": "锋",
    "銳": "锐", "錯": "错", "錫": "锡", "錄": "录", "鋼": "钢", "錦": "锦", "鍵": "键",
    "鍾": "钟", "鎮": "镇", "鏡": "镜", "長": "长", "門": "门", "閃": "闪", "閉": "闭",
    "問": "问", "閒": "闲", "間": "间", "悶": "闷", "開": "开", "閣": "阁", "閱": "阅",
    "聞": "闻", "閩": "闽", "關": "关", "闡": "阐", "隊": "队", "階": "阶", "陽": "阳",
    "陰": "阴", "陣": "阵", "陸": "陆", "陳": "陈", "陶": "陶", "陷": "陷", "隆": "隆",
    "隨": "随", "隱": "隐", "隸": "隶", "隻": "只", "雄": "雄", "雅": "雅", "集": "集",
    "雜": "杂", "雞": "鸡", "離": "离", "難": "难", "雲": "云", "電": "电", "需": "需",
    "震": "震", "霍": "霍", "霧": "雾", "露": "露", "霸": "霸", "靈": "灵", "靜": "静",
    "韓": "韩", "韻": "韵", "響": "响", "頁": "页", "頂": "顶", "項": "项", "順": "顺",
    "須": "须", "預": "预", "領": "领", "頭": "头", "頻": "频", "題": "题", "額": "额",
    "顏": "颜", "願": "愿", "類": "类", "顧": "顾", "顯": "显", "風": "风", "飄": "飘",
    "飛": "飞", "飯": "饭", "飲": "饮", "飾": "饰", "養": "养", "館": "馆", "首": "首",
    "香": "香", "馬": "马", "馳": "驰", "驅": "驱", "駁": "驳", "駐": "驻", "駕": "驾",
    "駛": "驶", "駝": "驼", "駿": "骏", "騎": "骑", "驗": "验", "驚": "惊", "體": "体",
    "高": "高", "髮": "发", "鬥": "斗", "魯": "鲁", "鮮": "鲜", "鯉": "鲤", "鯨": "鲸",
    "鳥": "鸟", "鳳": "凤", "鳴": "鸣", "鴉": "鸦", "鴨": "鸭", "鴻": "鸿", "鵝": "鹅",
    "鶴": "鹤", "鷹": "鹰", "鹽": "盐", "麗": "丽", "麥": "麦", "麵": "面", "黃": "黄",
    "點": "点", "黨": "党", "齊": "齐", "齒": "齿", "齡": "龄", "龍": "龙", "龜": "龟",
    "薩": "萨", "爾": "尔", "斯": "斯", "亞": "亚", "奧": "奥", "萊": "莱", "納": "纳",
    "蒂": "蒂", "諾": "诺", "弗": "弗", "朗": "朗", "西": "西", "科": "科", "貝": "贝",
})

# Prefer mainland Simplified Chinese overrides for prominent international cities
CITY_ZH_OVERRIDES = {
    ("US", "New York City"): "纽约",
    ("US", "San Francisco"): "旧金山",
    ("US", "Los Angeles"): "洛杉矶",
    ("US", "Cupertino"): "库比蒂诺",
    ("US", "Mountain View"): "山景城",
    ("US", "Seattle"): "西雅图",
    ("US", "Chicago"): "芝加哥",
    ("US", "Boston"): "波士顿",
    ("US", "Washington"): "华盛顿",
    ("US", "Houston"): "休斯敦",
    ("US", "San Jose"): "圣何塞",
    ("AU", "Sydney"): "悉尼",
    ("AU", "Melbourne"): "墨尔本",
    ("GB", "London"): "伦敦",
    ("FR", "Paris"): "巴黎",
    ("JP", "Tokyo"): "东京",
    ("JP", "Osaka"): "大阪",
    ("JP", "Kyoto"): "京都",
    ("KR", "Seoul"): "首尔",
    ("SG", "Singapore"): "新加坡",
    ("DE", "Berlin"): "柏林",
    ("DE", "Munich"): "慕尼黑",
    ("DE", "Frankfurt am Main"): "法兰克福",
    ("CA", "Toronto"): "多伦多",
    ("CA", "Vancouver"): "温哥华",
    ("CA", "Montreal"): "蒙特利尔",
    ("TW", "Taipei"): "台北",
    ("TW", "New Taipei"): "新北",
    ("TW", "Taichung"): "台中",
    ("TW", "Kaohsiung"): "高雄",
    ("TW", "Tainan"): "台南",
    ("TW", "Hsinchu"): "新竹",
    ("HK", "Hong Kong"): "香港",
    ("HK", "Kowloon"): "九龙",
    ("MO", "Macau"): "澳门",
}

TRAD_ONLY_CHARS = set("臺灣紐約倫東舊庫聖羅馬薩亞歐國島爾蘭頓漢達蘇維華廣門區縣鎮鄉開關頭橋濱澤長陽陰寧慶豐寶雲龍鳳義興連運邊鐵銅銀錦鶴鳥魯齊麗麥點場園圖學實寫寬對導層岡嶺峽巖師帶莊廟廠廳張強歸當錄徑從復應懷愛憲戰揚換擁擴數斷時晉曉書術機權條楊傑極構樂樓標樹檢櫻歡歲歷溫溝滅滿漁潔潛澤濟濤灘靈熱營燈獨獵獅獄獸獻瑪環現瓊產畫異疊療蓋盤盧眾確碼礦禮禪離種稱積穩窮競筆築節範籌簡糧紅級紀緯純納紛紙線練組細織終經結給統絲綿綠緊總績縫縮縱續罰習聯聲職聽肅勝騰臨舉艦藝萊葉藍藏藥蘆處號衛衝補裝製襲見規視覽覺觀計訂認討讓訓議訊記講許論設訪證評詞試詩誠話詳語誤說課調談請讀讚貝貞負貢財責賢敗貨質貧購貫貴費貼貿賀資賦賞賜賠賴賺賽贈贏趕趙趨躍車軌軍軟轉輪輕載較輔輝輩輯輸轄辭農遼遷過邁這進遠違遲適選遺遙鄧鄭鄰醫釋針釘鈴鉛銷鎖鋒銳錯錫鋼鍵鍾鏡閃閉問閒間悶閣閱聞閩闡隊階陣陸陳隨隱隸隻雞難電霧霸靜韓韻響頁頂項順須預領頻題額顏願類顧顯飄飯飲飾養館馳驅駐駕駛駿騎驗驚體髮鬥鮮鯉鯨鳴鴉鴨鴻鵝鷹鹽麵黨齒齡龜")
PURE_HAN_RE = re.compile(r"^[\u4e00-\u9fff·\-]+$")


def _tlat(x: float, y: float) -> float:
    r = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * math.sqrt(abs(x))
    r += (20.0 * math.sin(6.0 * x * PI) + 20.0 * math.sin(2.0 * x * PI)) * 2.0 / 3.0
    r += (20.0 * math.sin(y * PI) + 40.0 * math.sin(y / 3.0 * PI)) * 2.0 / 3.0
    r += (160.0 * math.sin(y / 12.0 * PI) + 320.0 * math.sin(y * PI / 30.0)) * 2.0 / 3.0
    return r


def _tlon(x: float, y: float) -> float:
    r = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * math.sqrt(abs(x))
    r += (20.0 * math.sin(6.0 * x * PI) + 20.0 * math.sin(2.0 * x * PI)) * 2.0 / 3.0
    r += (20.0 * math.sin(x * PI) + 40.0 * math.sin(x / 3.0 * PI)) * 2.0 / 3.0
    r += (150.0 * math.sin(x / 12.0 * PI) + 300.0 * math.sin(x / 30.0 * PI)) * 2.0 / 3.0
    return r


def wgs_to_gcj(lon: float, lat: float) -> tuple[float, float]:
    dlat = _tlat(lon - 105.0, lat - 35.0)
    dlon = _tlon(lon - 105.0, lat - 35.0)
    rlat = lat / 180.0 * PI
    m = math.sin(rlat)
    m = 1.0 - EE * m * m
    sm = math.sqrt(m)
    dlat = (dlat * 180.0) / ((A * (1.0 - EE)) / (m * sm) * PI)
    dlon = (dlon * 180.0) / (A / sm * math.cos(rlat) * PI)
    return lon + dlon, lat + dlat


def gcj_to_wgs(lon: float, lat: float) -> tuple[float, float]:
    wlon, wlat = lon, lat
    for _ in range(5):
        glon, glat = wgs_to_gcj(wlon, wlat)
        wlon += lon - glon
        wlat += lat - glat
    return wlon, wlat


def dp_simplify(pts: list[tuple[float, float]], eps: float) -> list[tuple[float, float]]:
    if len(pts) <= 4:
        return pts
    eps2 = eps * eps
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = pts[a]
        bx, by = pts[b]
        dx, dy = bx - ax, by - ay
        len2 = dx * dx + dy * dy
        max_d2 = -1.0
        idx = -1
        for i in range(a + 1, b):
            px, py = pts[i]
            if len2 == 0.0:
                d2 = (px - ax) ** 2 + (py - ay) ** 2
            else:
                t = ((px - ax) * dx + (py - ay) * dy) / len2
                t = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
                qx, qy = ax + t * dx, ay + t * dy
                d2 = (px - qx) ** 2 + (py - qy) ** 2
            if d2 > max_d2:
                max_d2 = d2
                idx = i
        if max_d2 > eps2 and idx != -1:
            keep[idx] = True
            stack.append((a, idx))
            stack.append((idx, b))
    return [p for p, k in zip(pts, keep) if k]


def encode_zigzag_varint(n: int, out: bytearray) -> None:
    v = ((n << 1) ^ (n >> 31)) & 0xFFFFFFFF
    while v >= 0x80:
        out.append((v & 0x7F) | 0x80)
        v >>= 7
    out.append(v)


def encode_uvarint(v: int, out: bytearray) -> None:
    while v >= 0x80:
        out.append((v & 0x7F) | 0x80)
        v >>= 7
    out.append(v)


class StringPool:
    def __init__(self) -> None:
        self.strings: list[str] = []
        self.index: dict[str, int] = {}

    def intern(self, s: str) -> int:
        if s in self.index:
            return self.index[s]
        idx = len(self.strings)
        self.strings.append(s)
        self.index[s] = idx
        return idx

    def pack(self) -> bytearray:
        out = bytearray()
        out += struct.pack("<I", len(self.strings))
        for s in self.strings:
            b = s.encode("utf-8")
            encode_uvarint(len(b), out)
            out += b
        return out


def pinyin_to_en(pinyin: str) -> str:
    # Convert "bei jing" -> "Beijing", "ha er bin" -> "Harbin" style title case
    joined = "".join(pinyin.strip().split())
    return joined.capitalize() if joined else ""


def build_china_counties(input_dir: Path, out_path: Path, eps: float = 0.0025) -> None:
    # Load level3 pinyin table for English romanization
    pinyin_by_id: dict[str, tuple[str, str]] = {}
    with open(input_dir / "ok_data_level3.csv", encoding="utf-8-sig") as f:
        r = csv.reader(f)
        next(r)
        for row in r:
            # id, pid, deep, name, pinyin_prefix, pinyin, ext_id, ext_name
            area_id, pid, _deep, _short, _prefix, pinyin, _ext_id, ext_name = row[:8]
            pinyin_by_id[area_id] = (pid, pinyin_to_en(pinyin))

    pool = StringPool()
    records = []

    with open(input_dir / "ok_geo.csv", encoding="utf-8-sig") as f:
        r = csv.reader(f)
        next(r)
        for row in r:
            area_id, pid, deep, name, ext_path, _geo, poly = row[:7]
            if deep != "2":
                continue
            poly = poly.strip()
            if not poly or poly == "EMPTY":
                continue

            parts = ext_path.strip().split()
            if len(parts) >= 3:
                prov_zh, city_zh, county_zh = parts[0], parts[1], parts[2]
            elif len(parts) == 2:
                prov_zh, city_zh, county_zh = parts[0], parts[0], parts[1]
            else:
                prov_zh = city_zh = county_zh = name.strip()

            # Resolve English pinyin names via id hierarchy
            county_en = pinyin_by_id.get(area_id, ("", ""))[1]
            city_pid, city_en = pinyin_by_id.get(pid, ("", ""))
            prov_en = pinyin_by_id.get(city_pid, ("", ""))[1] if city_pid else city_en

            if area_id.startswith("81"):
                prov_en = city_en = county_en = "Hong Kong"
            elif area_id.startswith("82"):
                prov_en = city_en = county_en = "Macau"

            is_sar = area_id[:2] in ("71", "81", "82")
            rings = []
            min_lon = 10**9
            max_lon = -10**9
            min_lat = 10**9
            max_lat = -10**9

            for ring_str in poly.split(";"):
                pts = []
                for p in ring_str.split(","):
                    p = p.strip()
                    if not p:
                        continue
                    lon, lat = map(float, p.split())
                    if not is_sar:
                        lon, lat = gcj_to_wgs(lon, lat)
                    pts.append((lon, lat))
                if len(pts) < 3:
                    continue
                simp = dp_simplify(pts, eps)
                q = []
                for lon, lat in simp:
                    qlon, qlat = round(lon * 10000), round(lat * 10000)
                    if not q or q[-1] != (qlon, qlat):
                        q.append((qlon, qlat))
                if len(q) >= 2 and q[0] == q[-1]:
                    q.pop()
                if len(q) >= 3:
                    for qlon, qlat in q:
                        if qlon < min_lon:
                            min_lon = qlon
                        if qlon > max_lon:
                            max_lon = qlon
                        if qlat < min_lat:
                            min_lat = qlat
                        if qlat > max_lat:
                            max_lat = qlat
                    rings.append(q)

            if not rings:
                continue

            records.append((
                pool.intern(prov_zh),
                pool.intern(city_zh),
                pool.intern(county_zh),
                pool.intern(prov_en),
                pool.intern(city_en),
                pool.intern(county_en),
                min_lon, max_lon, min_lat, max_lat,
                rings,
            ))

    buf = bytearray()
    buf += b"PGCN"
    buf += struct.pack("<HH", 1, len(records))
    buf += pool.pack()
    for (p_zh, c_zh, d_zh, p_en, c_en, d_en, min_lon, max_lon, min_lat, max_lat, rings) in records:
        buf += struct.pack("<HHHHHHiiiiH", p_zh, c_zh, d_zh, p_en, c_en, d_en, min_lon, max_lon, min_lat, max_lat, len(rings))
        for q in rings:
            buf += struct.pack("<Hii", len(q), q[0][0], q[0][1])
            px, py = q[0]
            for x, y in q[1:]:
                encode_zigzag_varint(x - px, buf)
                encode_zigzag_varint(y - py, buf)
                px, py = x, y

    out_path.write_bytes(buf)
    zlen = len(zlib.compress(buf, 6))
    print(f"Wrote {out_path.name}: {len(records)} counties, {len(pool.strings)} strings, raw={len(buf)/1024/1024:.2f} MB, deflate={zlen/1024/1024:.2f} MB")


def pick_best_zh_name(country: str, name_en: str, alt_names: str) -> str:
    if (country, name_en) in CITY_ZH_OVERRIDES:
        return CITY_ZH_OVERRIDES[(country, name_en)]
    if not alt_names:
        return ""
    candidates = []
    for raw in alt_names.split(","):
        s = raw.strip()
        if not s or len(s) > 12:
            continue
        if not PURE_HAN_RE.match(s):
            continue
        trad_count = sum(1 for ch in s if ch in TRAD_ONLY_CHARS)
        # Prefer simplified, shorter canonical names (avoid suffixes like 特别市 when short exists)
        penalty = trad_count * 10 + (3 if s.endswith(("特别市", "特別市", "都市")) else 0) + len(s) * 0.1
        candidates.append((penalty, s))
    if not candidates:
        return ""
    candidates.sort(key=lambda x: x[0])
    best = candidates[0][1]
    return best.translate(TRAD_TO_SIMP)


def build_global_cities(input_dir: Path, out_path: Path) -> None:
    pool = StringPool()

    # Load country names
    country_en_by_iso: dict[str, str] = {}
    with open(input_dir / "countryInfo.txt", encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            cols = line.rstrip("\n").split("\t")
            if len(cols) >= 5:
                iso2 = cols[0].strip()
                name_en = cols[4].strip()
                country_en_by_iso[iso2] = name_en

    # Load admin1 names
    admin1_en_by_key: dict[str, str] = {}
    with open(input_dir / "admin1CodesASCII.txt", encoding="utf-8") as f:
        for line in f:
            cols = line.rstrip("\n").split("\t")
            if len(cols) >= 2:
                admin1_en_by_key[cols[0].strip()] = cols[1].strip()

    country_table: list[tuple[str, int, int]] = []
    country_idx_map: dict[str, int] = {}
    def get_country_idx(iso2: str) -> int:
        if iso2 in country_idx_map:
            return country_idx_map[iso2]
        en = country_en_by_iso.get(iso2, iso2)
        zh = COUNTRY_ZH.get(iso2, en)
        idx = len(country_table)
        country_table.append((iso2, pool.intern(en), pool.intern(zh)))
        country_idx_map[iso2] = idx
        return idx

    admin1_idx_map: dict[str, int] = {}
    def get_admin1_idx(key: str) -> int:
        name = admin1_en_by_key.get(key, "")
        if not name:
            return 0xFFFF
        if name not in admin1_idx_map:
            admin1_idx_map[name] = pool.intern(name)
        return admin1_idx_map[name]

    cities = []
    with open(input_dir / "cities15000.txt", encoding="utf-8") as f:
        for line in f:
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 15:
                continue
            name_en = cols[1].strip()
            alt_names = cols[3]
            lat = float(cols[4])
            lon = float(cols[5])
            iso2 = cols[8].strip()
            admin1_code = cols[10].strip()
            if not iso2 or not name_en:
                continue

            c_idx = get_country_idx(iso2)
            a_str_idx = get_admin1_idx(f"{iso2}.{admin1_code}") if admin1_code else 0xFFFF
            en_str_idx = pool.intern(name_en)
            zh = pick_best_zh_name(iso2, name_en, alt_names)
            zh_str_idx = pool.intern(zh) if zh else 0xFFFF

            cities.append((
                round(lat * 10000),
                round(lon * 10000),
                c_idx,
                a_str_idx,
                en_str_idx,
                zh_str_idx,
            ))

    assert len(pool.strings) < 65535, f"String pool overflow: {len(pool.strings)}"

    buf = bytearray()
    buf += b"PGCT"
    buf += struct.pack("<HHI", 1, len(country_table), len(cities))
    buf += pool.pack()
    for iso2, en_idx, zh_idx in country_table:
        iso_bytes = iso2.encode("ascii")[:2].ljust(2, b" ")
        buf += iso_bytes + struct.pack("<HH", en_idx, zh_idx)
    for lat_e4, lon_e4, c_idx, a_str_idx, en_idx, zh_idx in cities:
        buf += struct.pack("<iiHHHH", lat_e4, lon_e4, c_idx, a_str_idx, en_idx, zh_idx)

    out_path.write_bytes(buf)
    zlen = len(zlib.compress(buf, 6))
    print(f"Wrote {out_path.name}: {len(cities)} cities, {len(country_table)} countries, {len(pool.strings)} strings, raw={len(buf)/1024/1024:.2f} MB, deflate={zlen/1024/1024:.2f} MB")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input-dir", required=True)
    parser.add_argument("--output-dir", required=True)
    parser.add_argument("--eps", type=float, default=0.0025)
    args = parser.parse_args()

    in_dir = Path(args.input_dir)
    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    build_china_counties(in_dir, out_dir / "cn_counties.bin", eps=args.eps)
    build_global_cities(in_dir, out_dir / "global_cities.bin")


if __name__ == "__main__":
    main()
