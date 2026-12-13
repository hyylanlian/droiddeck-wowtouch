local ns = ForeverGoUI
if not (ns and ns.app) then return end

-- The hub's Spellwheel page (design §2.4). Geometry rows go through Wheel.SetGeo: a refusal (the 4 dp gap guard) keeps the
-- value and shows why under the stepper. The hub is closed in combat; a change made from elsewhere then lays out after it.
local Wheel = ns.Wheel
local LIMITS = Wheel.LIMITS
local HINT = "修改立即生效；战斗中的修改将在战斗结束后生效。"

local register

-- mul shows a value scaled (the cluster scale as a percent); steps and limits come from Wheel.LIMITS.
local function stepper(ui, key, label, opts, mul)
	mul = mul or 1
	local limit = LIMITS[key]
	opts.min, opts.max, opts.step = limit[1] * mul, limit[2] * mul, limit[3] * mul
	opts.get = function() return Wheel.GetGeo()[key] * mul end
	opts.set = function(v) return Wheel.SetGeo({ [key] = v / mul }) end

	return ui.Stepper(key, label, opts)
end

local function dp(ui, key, label, desc) return stepper(ui, key, label, { unit = " dp", desc = desc }) end

-- Linking or reset changes which rows exist and clears stale refusals, so the page is built again.
local function setLink(on)
	local ok, why = Wheel.SetGeo({ linkSlots = on })
	if not ok then return ns.Print(why) end

	register()
end

local function build(_, ui)
	ui.Section("技能轮盘")
	ui.Toggle("wheel", "技能轮盘", { desc = "快捷菜单中也可用" })
	stepper(ui, "scale", "轮盘整体缩放", { unit = "%", fmt = "%.0f" }, 100)

	ui.Section("按钮")
	stepper(ui, "mainSize", "主按钮大小", { unit = " dp" })
	ui.Toggle("linkSlots", "两圈使用相同大小", { get = function() return Wheel.GetGeo().linkSlots end, set = setLink })
	if Wheel.GetGeo().linkSlots then
		dp(ui, "innerSlot", "技能按钮大小")
	else
		dp(ui, "innerSlot", "内圈大小")
		dp(ui, "outerSlot", "外圈大小")
	end
	stepper(ui, "innerN", "内圈按钮数", {})
	stepper(ui, "outerN", "外圈按钮数", { desc = "0 表示关闭该圈" })
	ui.Toggle("lockButtons", "锁定轮盘与快捷按钮", { desc = "长按不再拖出技能，按住 Shift 可移动" })

	ui.Section("形状")
	dp(ui, "innerGap", "主按钮到内圈", "间隙（边缘到边缘）")
	dp(ui, "rowGap", "圈与圈之间", "间隙（边缘到边缘）")
	stepper(ui, "arcStart", "弧线起点", { unit = "°" })
	stepper(ui, "arcSpan", "弧线跨度", { unit = "°" })
	stepper(ui, "pages", "页数", { desc = "滑动轮盘翻页" })

	ui.Section("显示")
	ui.Toggle("wheelFold", "无目标时隐藏内圈")
	ui.Toggle("wheelRow3Hide", "无目标时隐藏外圈")
	ui.Toggle("wheelEmptyFade", "淡淡显示空栏位")
	ui.Toggle("wheelShadow", "背景阴影", { desc = "让按钮在明亮背景上更清晰" })

	ui.Button("重置轮盘", function()
		Wheel.ResetGeo()
		register()
	end)
end

local SPEC = { title = "技能轮盘", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_wheel", order = 20, hint = HINT, build = build }
register = function() ns.Hub.AddPage("wheel", SPEC) end
register()
