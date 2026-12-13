local ns = ForeverGoUI
if not (ns and ns.app) then return end

-- The hub's Buttons page (design §2.4): every button by cluster (Spellwheel cluster, quick buttons, pet ring). Tapping one opens
-- its card at the top: size (its element scale), visible, and what it does. Quick buttons change their action and can be removed;
-- Bags and the target buttons can run a spell or macro instead of their own (Buttons.SetButtonAction). The app's keys are moved
-- and sized in Edit Mode, the quick button grid on the Layout page. The hub is closed in combat; every change lands out of combat.
local Buttons = ns.Buttons
local HINT = "点按按钮进行修改。"
local DOES = {
	menu = "打开菜单", stance = "你的姿态与形态", pet = "宠物的动作",
	["key:JUMP"] = "跳跃", ["key:USE"] = "使用与交互", ["key:MIC"] = "语音聊天",
}

local selected, register

local function cluster(id, def)
	if id == "pet" then return "pet" end
	if id:match("^quick:") then return "quick" end
	if def.link == "wheel" or id:match("^key:") then return "wheel" end
end

local function defOf(id)
	for _, def in ipairs(ns.Elements()) do if def.id == id then return def end end
end

local function select(id)
	selected = id
	register()
end

local function quickCount() return ns.char and ns.char.quick.n or 0 end

local function actionName(entry)
	if not entry then return "空" end

	local kind, id = entry.kind, entry.id
	if kind == "spell" then return entry.name or "技能" end
	if kind == "item" then return GetItemInfo and GetItemInfo(id) or "物品" end

	return tostring(id)
end

-- Our spellbook as a picker: a tap there runs apply(item) and comes back here.
local function pick(def, apply)
	ns.Actions.Pick(def.name, function(item)
		apply(item)
		ns.Hub.Open("buttons")
	end)
	ns.Book.Open()
end

local function placeQuick(i) return function(item) Buttons.SetQuick(i, ns.Slotless.FromBook(item)) end end

local function setPlace(id, key, value)
	local place = ns.Place(id)
	place[key] = value
	ns.SetPlace(id, place)
end

local function card(ui, def)
	local id = def.id
	ui.Section(def.name)
	if id:match("^key:") then
		ui.Info("作用", function() return DOES[id] or "" end, { desc = "应用按键：在“布局”页移动和缩放" })
		return ui.Button("关闭", function() select(nil) end)
	end

	ui.Stepper("button:scale", "大小", {
		min = def.minScale * 100, max = def.maxScale * 100, step = 5, unit = "%", fmt = "%.0f",
		get = function() return (ns.Place(id).scale or 1) * 100 end, set = function(v) setPlace(id, "scale", v / 100) end,
	})
	ui.Toggle("button:visible", "可见", {
		get = function() return ns.Place(id).visible ~= false end, set = function(v) setPlace(id, "visible", v) end,
		disabled = id == "menu" and function() return "打开此菜单的唯一途径" end or nil,
	})

	local i = tonumber(id:match("^quick:(%d+)$"))
	if i then
		ui.Info("动作", function() return actionName(Buttons.QuickEntry(i)) end)
		ui.Button("更改动作", function() pick(def, placeQuick(i)) end)
		ui.Button("移除按钮", function()
			if ns.RemoveQuick(i) then select(nil) end
		end)
	elseif Buttons.Customizable(id) then
		ui.Info("动作", function()
			local cfg = Buttons.ButtonAction(id)
			return cfg and cfg.name or "自身动作"
		end)
		ui.Button("选择技能或宏", function()
			pick(def, function(item)
				local cfg = ns.Actions.Describe(item)
				if cfg then Buttons.SetButtonAction(id, cfg) end
			end)
		end)
		ui.Button("使用自身动作", function() Buttons.SetButtonAction(id, nil) end, { disabled = function() return not Buttons.ButtonAction(id) and "" or nil end })
	else
		ui.Info("作用", function() return DOES[id] or "" end)
	end
	ui.Button("关闭", function() select(nil) end)
end

local function list(ui, kind)
	for _, def in ipairs(ns.Elements()) do
		local id = def.id
		if cluster(id, def) == kind then ui.Button(def.name, function() select(id) end) end
	end
end

local function build(_, ui)
	local def = selected and defOf(selected)
	if def then card(ui, def) end

	ui.Section("技能轮盘区")
	list(ui, "wheel")

	ui.Section("快捷按钮")
	ui.Toggle("quickButtons", "快捷按钮")
	ui.Stepper("quickCount", "数量", {
		min = 0, max = Buttons.MAX_QUICK, parent = "quickButtons", get = quickCount,
		set = function(v)
			local ok = v > quickCount() and ns.AddQuick() or v < quickCount() and ns.RemoveQuick(quickCount())
			if not ok then return false, "暂不可用" end

			register()
		end,
	})
	list(ui, "quick")

	ui.Section("宠物")
	ui.Toggle("petCluster", "宠物环")
	list(ui, "pet")
end

local SPEC = { title = "按钮", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_buttons", order = 30, hint = HINT, build = build }
register = function() ns.Hub.AddPage("buttons", SPEC) end
register()
