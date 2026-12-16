local _, ns = ...
if not ns.app then return end

-- /ftui (/forevergo, /fgo). The Options > AddOns page and `open` are touch only (ForeverGo_Touch/TouchCore.lua).
-- ns.OPTION_ROWS: every key in ns.DEFAULTS with its label and kind (check, or slider with min/max/step), for the hub pages.

local DUMP_SYSTEMS = { "MinimapCluster", "ObjectiveTrackerFrame", "BuffFrame", "DebuffFrame", "ChatFrame1", "MicroMenuContainer", "BagsBar" }

local function check(key, label) return { key = key, label = label, kind = "check" } end
local function slider(key, label, min, max, step) return { key = key, label = label, kind = "slider", min = min, max = max, step = step } end

local ROWS = {
	{ header = "总控" },
	check("touch", "触控模式"),
	check("addonUi", "触控界面（以下所有项）"),
	{ header = "游戏窗口" },
	check("dockLeft", "窗口停靠左侧并放大"),
	check("oneWindow", "一次只开一个窗口"),
	slider("windowScale", "窗口缩放", 1, 2.4, 0.05),
	check("dim", "停靠窗口背后变暗"),
	slider("dimAlpha", "变暗程度", 0.1, 0.8, 0.05),
	check("bigClose", "更大的关闭按钮"),
	check("winCharacter", "角色与观察"),
	check("winSpells", "法术书、天赋、训练师"),
	check("winMap", "世界地图与任务日志"),
	check("winSocial", "好友、公会、社区"),
	check("winGroup", "队伍查找器"),
	check("winCollections", "收藏、冒险指南、成就"),
	check("winNpc", "商人、任务、邮件、交易"),
	check("winBank", "银行与拍卖行"),
	check("winMenus", "游戏菜单、选项、弹窗"),
	check("winOther", "其他窗口"),
	{ header = "背包" },
	check("bags", "背包停靠左侧"),
	check("combinedBags", "合并为一个背包"),
	slider("bagScale", "背包缩放", 1, 2.6, 0.05),
	{ header = "游戏 HUD" },
	check("hud", "使用触控 HUD 布局"),
	check("hudTracker", "移动任务追踪"),
	check("questBox", "使用 ForeverGo 任务框"),
	check("hudMinimap", "移动小地图"),
	check("hudBuffs", "移动增益与减益"),
	check("hudChat", "移动聊天窗口"),
	check("hudMicroMenu", "移动微型菜单与背包栏"),
	{ header = "聊天" },
	check("chatPreview", "聊天折叠为简短预览"),
	slider("chatPreviewLines", "预览行数", 1, 8, 1),
	{ header = "附加" },
	check("beacon", "窗口开启信标像素"),
	{ header = "技能轮盘与按钮" },
	check("wheel", "技能轮盘"),
	check("wheelFold", "无目标时隐藏第 1 圈（内 5 个）"),
	check("wheelRow3Hide", "无目标时隐藏第 2 圈（外 7 个）"),
	check("wheelEmptyFade", "淡淡显示空栏位"),
	check("quickButtons", "快捷按钮"),
	check("lockButtons", "锁定轮盘与快捷按钮"),
	check("petCluster", "宠物按钮环"),
	{ header = "触控界面" },
	check("hudHideBars", "隐藏原始动作条"),
	check("hudUnitFrames", "放置玩家、目标与施法条"),
	check("winSideFit", "收窄宽窗口以适配停靠"),
	check("itemMenu", "大号物品菜单"),
	check("touchStyle", "触控时使用鼠标界面风格"),
	check("padStyle", "手柄连接时使用手柄界面风格"),
	{ header = "游戏手感" },
	check("feelTargeting", "触控友好的选中与交互"),
	check("feelCamera", "直接镜头（无平滑）"),
	check("autoLoot", "自动拾取"),
	check("castOnDown", "按下即施法"),
	check("stickLock", "锁定摇杆位置"),
	check("bigNameplates", "大号姓名板"),
	check("hideTutorials", "隐藏教程弹窗"),
}
ns.OPTION_ROWS = ROWS

local function say(msg) ns.Print(msg) end

local function fractions(frame)
	local left, top, right, bottom = frame:GetLeft(), frame:GetTop(), frame:GetRight(), frame:GetBottom()
	if not (left and top and right and bottom) then return nil end

	local w, h = ns.Screen()
	local k = frame:GetEffectiveScale() / UIParent:GetEffectiveScale()
	local function round(v) return math.floor(v * 1000 + 0.5) / 1000 end

	return { scale = round(frame:GetScale()), left = round(left * k / w), top = round(1 - top * k / h), right = round(right * k / w), bottom = round(1 - bottom * k / h) }
end

local function dumpNames()
	local names = {}
	for name in pairs(type(UIPanelWindows) == "table" and UIPanelWindows or {}) do names[#names + 1] = name end
	table.sort(names)
	names[#names + 1] = "ContainerFrameCombinedBags"
	for i = 1, 13 do names[#names + 1] = "ContainerFrame" .. i end
	for _, name in ipairs(DUMP_SYSTEMS) do names[#names + 1] = name end

	return names
end

local function dump()
	local result, shown = {}, 0
	for _, name in ipairs(dumpNames()) do
		local frame = _G[name]
		local box = type(frame) == "table" and frame.IsShown and frame:IsShown() and fractions(frame)
		if box then
			result[name] = box
			shown = shown + 1
			say(string.format("%s: scale %.2f  L %.3f  T %.3f  R %.3f  B %.3f", name, box.scale, box.left, box.top, box.right, box.bottom))
		end
	end
	if ns.db then ns.db.lastDump = result end
	if shown == 0 then say("dump: no managed window, bag or HUD system is shown") end
end

local function beaconString()
	local bits = ns.BeaconBits and ns.BeaconBits()
	if type(bits) == "string" then return bits end
	if type(bits) ~= "table" then return string.rep("-", 25) end

	local out = {}
	for i = 1, 25 do out[i] = bits[i] and bits[i] ~= 0 and "1" or "0" end

	return table.concat(out)
end

local function blockedText(row)
	return string.format("%s %s t=%s combat=%s", row.addon, row.func, tostring(row.t), tostring(row.combat))
end

local function layoutText(row)
	return string.format("#%s %s style=%s session=%s %s t=%s", tostring(row.index), row.name, tostring(row.style), row.session, row.reason, tostring(row.t))
end

local function printTail(tag, list, text)
	if type(list) ~= "table" or #list == 0 then return say(tag .. ": none") end

	for i = math.max(1, #list - 4), #list do say(tag .. ": " .. text(list[i])) end
end

local function status()
	for _, line in ipairs(ns.Status()) do say(line) end
	local w, h = ns.Screen()
	say(string.format("touch %s  addonUi %s  dockLeft %s  stamp %s", tostring(ns.Get("touch")), tostring(ns.Get("addonUi")), tostring(ns.On("dockLeft")), tostring(ns.app.stamp)))
	-- ns.Dock lives in ForeverGo_Touch.
	local dock = ns.Dock and ns.Dock()
	if dock then say(string.format("screen %.0f x %.0f  dock L %.0f R %.0f T %.0f topWide %.0f narrowR %.0f B %.0f", w, h, dock.left, dock.right, dock.top, dock.topWide, dock.narrowRight, dock.bottom)) end
	say(string.format("windowScale %s  panelRight %s", tostring(ns.Get("windowScale")), tostring(ns.PanelRight())))
	say(string.format("session %s  page %s  beacon %s", tostring(ns.Session()), tostring(ns.Wheel and ns.Wheel.page or "-"), beaconString()))
	local db = ns.db
	printTail("blocked", db and db.blocked, blockedText)
	printTail("layout", db and db.layoutDiag, layoutText)
end

-- /fgo pad: what the game sees of gamepads, read only. An empty list in touch mode after a stick push is the AFK pad drop.
local function pad()
	local api = C_GamePad or {}
	local ok, ids = pcall(api.GetAllDeviceIDs)
	local list = ok and type(ids) == "table" and table.concat(ids, ",") or "?"
	say(string.format("pads {%s}  active %s  enabled %s  GamePadEnable %s", list, tostring(api.GetActiveDeviceID and api.GetActiveDeviceID()),
		tostring(api.IsEnabled and api.IsEnabled()), tostring(GetCVar("GamePadEnable"))))
end

local function setScale(arg)
	local value = tonumber(arg)
	if not value then return say("scale <1.0-2.4>") end

	ns.Set("windowScale", math.max(1, math.min(2.4, value)))
	say("windowScale " .. ns.Get("windowScale"))
end

local function handle(input)
	local cmd, rest = (input or ""):lower():match("^%s*(%S*)%s*(.-)%s*$")
	if cmd == "" then
		if ns.Hub then return ns.Hub.Open() end

		return say("ForeverGo 设置在触控模式下可用。/fgo edit 可移动语音按钮。")
	end
	if cmd == "on" or cmd == "off" then
		ns.SetSessionOff(cmd == "off")
		return say(cmd == "off" and "off until /ftui on or reload" or "on")
	end
	if cmd == "scale" then return setScale(rest) end
	if cmd == "pad" then return pad() end
	if cmd == "status" then return status() end
	if cmd == "open" then
		if not ns.OpenWindow then return say("open 仅在触控模式下可用") end

		return ns.OpenWindow(rest)
	end
	if cmd == "dump" then return dump() end
	if cmd == "hud" then
		for _, line in ipairs(ns.HudReport and ns.HudReport() or { "hud is not loaded" }) do say(line) end
		return
	end
	if cmd == "edit" then
		local edit = ns.EditMode or ns.PadEdit
		if not (edit and edit.Toggle) then return say("编辑模式未加载") end

		return edit.Toggle()
	end
	if cmd == "diag" and rest == "clear" then
		if ns.db then ns.db.blocked, ns.db.layoutDiag = nil, nil end
		return say("诊断已清除")
	end

	say("/ftui [on|off|scale <n>|status|pad|open <window>|dump|hud|edit|diag clear]")
end

SLASH_FTUI1 = "/ftui"
SLASH_FTUI2 = "/forevergo"
SLASH_FTUI3 = "/fgo"
SlashCmdList.FTUI = handle
