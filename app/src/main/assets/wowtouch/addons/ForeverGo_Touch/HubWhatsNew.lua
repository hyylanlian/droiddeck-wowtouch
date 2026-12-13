local ns = ForeverGoUI
if not (ns and ns.app) then return end

-- The hub's What's new page: one section per version, newest first, one bullet per line. The newest version counts as
-- seen once the page is opened (ns.db.whatsNewSeen); until then spec.badge() is true for the tab's "new" marker. A version
-- with no items is never new.
local NEWS = {
	{ version = "0.4.0", date = "2026-12-09", items = {
		"插件更名为 ForeverGo，与应用一致；原有设置、布局和快捷按钮都会保留。",
		"全新的 ForeverGo 设置窗口：从侧边栏、应用的快捷菜单或 /forevergo 打开。",
		"技能轮盘页：整体缩放、主按钮与技能按钮大小、每圈按钮数、间隙以及 1 到 4 页，按角色保存。",
		"布局页：直接在设置窗口中移动、缩放和隐藏 HUD 元素。",
		"按钮与动作页：设置每个按钮的功能，并把技能、物品和宏拖到轮盘上。",
		"队伍页：队伍框架的宽度、高度与边框。",
		"目标超出距离时技能按钮会变红。",
		"增益与减益位于右上角，与手柄布局一致；新出现的增益会短暂显示提示。",
		"手柄模式：镜头跟随左摇杆。",
		"在此修改的设置会被保留：应用不再重置它们，并在关闭游戏前保存。",
	} },
}

local GAP, INDENT = 4, 8
local EMPTY = "此版本暂无更新说明。"

local WhatsNew = { NEWS = NEWS }
ns.WhatsNew = WhatsNew

function WhatsNew.IsNew()
	local top = NEWS[1]
	if not (top and ns.db and #top.items > 0) then return false end

	return ns.db.whatsNewSeen ~= top.version
end

-- A wrapped text block at the page's cursor; the hub's Info row is one line high.
local function note(page, text)
	local fs = page.content:CreateFontString(nil, "ARTWORK", "GameFontHighlight")
	fs:SetJustifyH("LEFT")
	fs:SetWidth(page.content:GetWidth() - 2 * INDENT)
	fs:SetText(text)
	fs:SetPoint("TOPLEFT", INDENT, -page.y)
	page.y = page.y + fs:GetStringHeight() + 2 * GAP
	page.content:SetHeight(page.y)
end

local function build(page, ui)
	for _, entry in ipairs(NEWS) do
		local date = entry.date ~= "" and entry.date
		ui.Section(date and entry.version .. " · " .. date or entry.version)
		for _, item in ipairs(entry.items) do note(page, "• " .. item) end
		if #entry.items == 0 then note(page, EMPTY) end
	end
	if NEWS[1] then ns.db.whatsNewSeen = NEWS[1].version end
end

ns.Hub.AddPage("whatsnew", { title = "更新内容", icon = "Interface\\AddOns\\ForeverGo\\Art\\tab_whatsnew", order = 80, hint = "近期 ForeverGo 版本的改动。", badge = WhatsNew.IsNew, build = build })
