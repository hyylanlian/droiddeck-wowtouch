local ns = ForeverGoUI
if not (ns and ns.app) then return end

-- Hub pages Windows/HUD, Feel and App link. Labels and ranges come from ns.OPTION_ROWS (Options.lua). A row greys while any
-- master above it is off: the parent chain of the app's Touch controls screen (AccountSettingsScreens.kt TOUCH_GROUPS).
-- Launch CVar keys are only stored here: the app writes them to Config.wtf before the next launch (Feel.lua), never SetCVar.

local LAUNCH_NOTE = "游戏下次启动时生效"
local APP_NOTE = "在 ForeverGo 应用中设置：设置 > 触控控制"
local WINDOWS = { "winCharacter", "winSpells", "winMap", "winSocial", "winGroup", "winCollections", "winNpc", "winBank", "winMenus", "winOther" }
local LAUNCH = { feelTargeting = true, feelCamera = true, autoLoot = true, castOnDown = true, bigNameplates = true, hideTutorials = true, combinedBags = true }

local PARENT = { oneWindow = "dockLeft", windowScale = "dockLeft", dim = "dockLeft", dimAlpha = "dim", bigClose = "dockLeft", winSideFit = "dockLeft" }
for _, key in ipairs(WINDOWS) do PARENT[key] = "dockLeft" end
for _, key in ipairs({ "hudTracker", "hudMinimap", "hudBuffs", "hudChat", "hudMicroMenu" }) do PARENT[key] = "hud" end
PARENT.questBox, PARENT.combinedBags, PARENT.bagScale, PARENT.chatPreviewLines = "hudTracker", "bags", "bags", "chatPreview"

local APP_ROWS = {
	{ "touch", "触控模式" }, { "addonUi", "触控窗口与 HUD" }, { "uiMode", "界面模式" },
	{ "stick", "移动摇杆" }, { "stickAutoRun", "摇杆自动奔跑" }, { "mic", "语音按钮" },
	{ "kbSwipe", "键盘滑动" }, { "keyButtons", "跳跃与交互按钮" }, { "modLatch", "Shift、Ctrl 和 Alt 按钮" },
	{ "twoFingerTurn", "双指转向" }, { "padHandoff", "连接手柄时隐藏控件" }, { "haptics", "震动" },
	{ "padKeyboard", "手柄键盘" }, { "padVoice", "手柄语音" },
}

local OPTION = {}
for _, row in ipairs(ns.OPTION_ROWS) do if row.key then OPTION[row.key] = row end end

local function active(key)
	local parent = PARENT[key]

	return not parent or (not not ns.Get(parent) and active(parent))
end

local function add(ui, key)
	local spec = OPTION[key]
	local opts = { desc = LAUNCH[key] and LAUNCH_NOTE or nil, disabled = PARENT[key] and function() return not active(key) and "" or nil end }
	if spec.kind ~= "slider" then return ui.Toggle(key, spec.label, opts) end

	opts.min, opts.max, opts.step = spec.min, spec.max, spec.step
	return ui.Stepper(key, spec.label, opts)
end

-- groups: { { title, key, key, ... }, ... }
local function addGroups(ui, groups)
	for _, group in ipairs(groups) do
		ui.Section(group[1])
		for i = 2, #group do add(ui, group[i]) end
	end
end

local function show(v)
	if type(v) == "boolean" then return v and "开" or "关" end

	return tostring(v)
end

local function save()
	if InCombatLockdown() then return ns.Print("战斗结束后保存并重载") end

	-- ReloadUI from a hub button is forbidden on this client; the confirm's secure /reload button is not.
	ns.Confirm("重载界面以保存这些设置？", ReloadUI, RELOADUI or "重载界面", CANCEL)
end

ns.Hub.AddPage("windows", { title = "窗口/HUD", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_windows", order = 50, hint = "修改立即生效；战斗中会等到战斗结束。", build = function(_, ui)
	addGroups(ui, {
		{ "窗口", "dockLeft", "oneWindow", "windowScale", "dim", "dimAlpha", "bigClose", "winSideFit", "itemMenu" },
		{ "哪些窗口停靠", unpack(WINDOWS) },
		{ "背包", "bags", "bagScale" },
		{ "HUD", "hud", "hudTracker", "questBox", "hudMinimap", "hudBuffs", "hudChat", "hudMicroMenu", "hudHideBars", "hudUnitFrames" },
		{ "聊天", "chatPreview", "chatPreviewLines" },
	})
end })

ns.Hub.AddPage("feel", { title = "手感", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_feel", order = 70, build = function(_, ui)
	addGroups(ui, {
		{ "界面风格", "touchStyle", "padStyle" },
		{ "游戏手感", "feelTargeting", "feelCamera", "autoLoot", "castOnDown", "bigNameplates", "hideTutorials", "combinedBags" },
		{ "移动摇杆", "stickLock" },
	})
	ui.Section("主按钮")
	ui.Toggle("questSteps", "任务步骤", { desc = "打开任务窗口时，主按钮依次打开、接受并交付任务" })
	ui.Toggle("blizzInteract", "使用暴雪交互（实验）", { desc = "主按钮按下暴雪的控制器交互按钮" })
	ui.Section("震动")
	ui.Toggle("haptics", "战斗、低血量和警报时震动")
end })

ns.Hub.AddPage("app", { title = "应用联动", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_app", order = 90, hint = "ForeverGo 应用下发的设置，请在应用中修改。", build = function(_, ui)
	local app = ns.app
	local screen = type(app.screen) == "table" and app.screen or {}
	ui.Section("会话")
	ui.Info("模式", function() return ns.SessionMode and ns.SessionMode() or ns.Session() and "触控" or "手柄或桌面" end)
	ui.Info("应用设置", function() return ("v%s，版本戳 %s"):format(tostring(app.v or 3), tostring(app.stamp or 0)) end)
	ui.Info("屏幕", function() return ("%sx%s, %s"):format(tostring(screen.w or "?"), tostring(screen.h or "?"), tostring(screen.density or "?")) end)
	ui.Info("信标", function() return ns.BeaconBits and ns.BeaconBits() or "-" end)

	ui.Section("触控控制")
	for _, row in ipairs(APP_ROWS) do ui.Info(row[2], function() return show(ns.Get(row[1])) end, { desc = APP_NOTE }) end

	ui.Section("保存")
	ui.Info("更改", function() return ns.IsDirty() and "尚未保存" or "已全部保存" end, { desc = "重载或退出时写入磁盘" })
	ui.Button("保存并重载", save, { disabled = function() return not ns.IsDirty() and "" or nil end })
	ui.Button("与应用重新同步", function() ns.Fire("FWT_ENABLED", ns.Session()) end)
end })
