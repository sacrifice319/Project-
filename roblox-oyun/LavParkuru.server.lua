--[[
	LAV PARKURU  -  Roblox Studio için tek dosyalık parkur (obby) oyunu
	Kurulum: Bu dosyanın TAMAMINI kopyalayın, Roblox Studio'da
	ServerScriptService içine yeni bir "Script" ekleyip içine yapıştırın, sonra Play'e basın.
	Harita, kontrol noktaları, altınlar ve skor tablosu otomatik oluşturulur.
]]

local Players = game:GetService("Players")
local TweenService = game:GetService("TweenService")
local RunService = game:GetService("RunService")
local Lighting = game:GetService("Lighting")

---------------------------------------------------------------------
-- AYARLAR
---------------------------------------------------------------------
local AYAR = {
	ALTIN_YENIDEN_DOGMA = 10,   -- toplanan altın kaç saniye sonra geri gelir
	KAYBOLAN_SURE = 3,          -- kaybolan platform kaç saniye görünmez kalır
	CUBUK_HIZI = 1.6,           -- dönen lav çubuğunun hızı
	BITIS_ODULU = 25,           -- parkuru bitirince verilen altın
}

local RENK = {
	zemin = Color3.fromRGB(70, 70, 80),
	platform = Color3.fromRGB(90, 160, 255),
	kaybolan = Color3.fromRGB(255, 200, 60),
	lav = Color3.fromRGB(255, 70, 20),
	kontrol = Color3.fromRGB(60, 220, 110),
	altin = Color3.fromRGB(255, 215, 0),
	bitis = Color3.fromRGB(255, 240, 120),
}

---------------------------------------------------------------------
-- YARDIMCI FONKSİYONLAR
---------------------------------------------------------------------
local eski = workspace:FindFirstChild("LavParkuru")
if eski then eski:Destroy() end

local HARITA = Instance.new("Folder")
HARITA.Name = "LavParkuru"
HARITA.Parent = workspace

local function parca(ozellikler, sinif)
	local p = Instance.new(sinif or "Part")
	p.Anchored = true
	p.TopSurface = Enum.SurfaceType.Smooth
	p.BottomSurface = Enum.SurfaceType.Smooth
	p.Material = Enum.Material.SmoothPlastic
	for k, v in pairs(ozellikler) do
		if k ~= "Parent" then p[k] = v end
	end
	p.Parent = ozellikler.Parent or HARITA
	return p
end

local function insansiBul(hit)
	local model = hit and hit.Parent
	if not model then return nil end
	local hum = model:FindFirstChildOfClass("Humanoid")
	if hum and hum.Health > 0 then
		return hum, Players:GetPlayerFromCharacter(model)
	end
	return nil
end

local function yaziEkle(part, metin, renk)
	local bb = Instance.new("BillboardGui")
	bb.Size = UDim2.fromOffset(200, 50)
	bb.StudsOffset = Vector3.new(0, 5, 0)
	bb.AlwaysOnTop = false
	bb.MaxDistance = 120
	local t = Instance.new("TextLabel")
	t.Size = UDim2.fromScale(1, 1)
	t.BackgroundTransparency = 1
	t.Text = metin
	t.TextScaled = true
	t.Font = Enum.Font.FredokaOne
	t.TextColor3 = renk or Color3.new(1, 1, 1)
	t.TextStrokeTransparency = 0
	t.Parent = bb
	bb.Parent = part
end

---------------------------------------------------------------------
-- TEHLİKE (LAV) SİSTEMİ
---------------------------------------------------------------------
local tehlikeler = {}

local function oldur(hit)
	local hum = insansiBul(hit)
	if hum then hum.Health = 0 end
end

local function lavYap(p)
	p.Color = RENK.lav
	p.Material = Enum.Material.Neon
	p.Touched:Connect(oldur)
	table.insert(tehlikeler, p)
	return p
end

-- Hareket eden lav parçaları duran oyunculara değebilir; Touched her zaman
-- tetiklenmediği için kısa aralıklarla ayrıca kontrol ediyoruz.
local tehlikeFiltre = OverlapParams.new()
tehlikeFiltre.FilterType = Enum.RaycastFilterType.Exclude
tehlikeFiltre.FilterDescendantsInstances = { HARITA }
task.spawn(function()
	while true do
		task.wait(0.1)
		for _, p in ipairs(tehlikeler) do
			if p.Parent and p.Size.Magnitude < 100 then
				for _, hit in ipairs(workspace:GetPartsInPart(p, tehlikeFiltre)) do
					oldur(hit)
				end
			end
		end
	end
end)

---------------------------------------------------------------------
-- SKOR TABLOSU
---------------------------------------------------------------------
local kontrolNoktalari = {} -- [numara] = CFrame
local bitirenler = {}

local function oyuncuGeldi(oyuncu)
	local ls = Instance.new("Folder")
	ls.Name = "leaderstats"
	local seviye = Instance.new("IntValue")
	seviye.Name = "Seviye"
	seviye.Parent = ls
	local altin = Instance.new("IntValue")
	altin.Name = "Altın"
	altin.Parent = ls
	ls.Parent = oyuncu

	oyuncu.CharacterAdded:Connect(function(karakter)
		local kok = karakter:WaitForChild("HumanoidRootPart", 5)
		task.wait(0.1)
		local cf = kontrolNoktalari[seviye.Value]
		if kok and cf and seviye.Value > 0 then
			karakter:PivotTo(cf + Vector3.new(0, 4, 0))
		end
	end)
end
Players.PlayerAdded:Connect(oyuncuGeldi)
for _, o in ipairs(Players:GetPlayers()) do task.spawn(oyuncuGeldi, o) end

Players.PlayerRemoving:Connect(function(oyuncu)
	bitirenler[oyuncu] = nil
end)

local function altinVer(oyuncu, miktar)
	local ls = oyuncu and oyuncu:FindFirstChild("leaderstats")
	if ls then ls["Altın"].Value += miktar end
end

---------------------------------------------------------------------
-- HARİTA PARÇALARI
---------------------------------------------------------------------
local Y = 20 -- platformların yüksekliği

-- Lav zemini (düşen yanar)
lavYap(parca({
	Name = "LavZemin",
	Size = Vector3.new(800, 2, 200),
	Position = Vector3.new(250, 2, 0),
	Material = Enum.Material.CrackedLava,
}))
tehlikeler[#tehlikeler].Material = Enum.Material.CrackedLava

-- Başlangıç
parca({ Name = "Baslangic", Size = Vector3.new(24, 1, 24), Position = Vector3.new(-12, Y, 0), Color = RENK.zemin })
local dogma = parca({
	Name = "Dogma",
	Size = Vector3.new(6, 1, 6),
	Position = Vector3.new(-12, Y + 1, 0),
	Color = RENK.kontrol,
	Material = Enum.Material.Neon,
}, "SpawnLocation")
dogma.Duration = 0
yaziEkle(dogma, "LAV PARKURU", RENK.altin)
kontrolNoktalari[0] = dogma.CFrame

local altinlar = {}
local function altin(pos)
	local a = parca({
		Name = "Altin",
		Shape = Enum.PartType.Cylinder,
		Size = Vector3.new(0.5, 3, 3),
		Color = RENK.altin,
		Material = Enum.Material.Neon,
		CanCollide = false,
		CFrame = CFrame.new(pos),
	})
	local aktif = true
	a.Touched:Connect(function(hit)
		if not aktif then return end
		local _, oyuncu = insansiBul(hit)
		if not oyuncu then return end
		aktif = false
		a.Transparency = 1
		altinVer(oyuncu, 1)
		task.delay(AYAR.ALTIN_YENIDEN_DOGMA, function()
			a.Transparency = 0
			aktif = true
		end)
	end)
	table.insert(altinlar, { parca = a, merkez = pos })
end

local function kontrolNoktasi(no, x, y)
	local k = parca({
		Name = "KontrolNoktasi" .. no,
		Size = Vector3.new(12, 1, 12),
		Position = Vector3.new(x + 6, y, 0),
		Color = RENK.kontrol,
		Material = Enum.Material.Neon,
	})
	yaziEkle(k, "Seviye " .. no, RENK.kontrol)
	kontrolNoktalari[no] = k.CFrame
	k.Touched:Connect(function(hit)
		local _, oyuncu = insansiBul(hit)
		local ls = oyuncu and oyuncu:FindFirstChild("leaderstats")
		if ls and ls.Seviye.Value < no then
			ls.Seviye.Value = no
		end
	end)
	return x + 12
end

local function platform(x, y, z, sx, sz, renk)
	return parca({
		Size = Vector3.new(sx, 1, sz),
		Position = Vector3.new(x + sx / 2, y, z),
		Color = renk or RENK.platform,
	})
end

local x = 0

---------------------------------------------------------------------
-- SEVİYE 1: Atlama platformları
---------------------------------------------------------------------
x = kontrolNoktasi(1, x, Y)
for i = 1, 5 do
	x += 6
	local z = (i % 2 == 0) and 4 or -4
	platform(x, Y, z, 6, 6)
	if i == 3 then altin(Vector3.new(x + 3, Y + 3, z)) end
	x += 6
end

---------------------------------------------------------------------
-- SEVİYE 2: Kaybolan platformlar
---------------------------------------------------------------------
x += 5
x = kontrolNoktasi(2, x, Y)
for i = 1, 6 do
	x += 5
	local p = platform(x, Y, 0, 6, 6, RENK.kaybolan)
	p.Material = Enum.Material.Glass
	local kayboluyor = false
	p.Touched:Connect(function(hit)
		if kayboluyor or not insansiBul(hit) then return end
		kayboluyor = true
		local tw = TweenService:Create(p, TweenInfo.new(0.7), { Transparency = 1 })
		tw:Play()
		tw.Completed:Wait()
		p.CanCollide = false
		task.wait(AYAR.KAYBOLAN_SURE)
		p.CanCollide = true
		p.Transparency = 0
		kayboluyor = false
	end)
	if i == 4 then altin(Vector3.new(x + 3, Y + 3, 0)) end
	x += 6
end

---------------------------------------------------------------------
-- SEVİYE 3: Dönen lav çubuğu
---------------------------------------------------------------------
x += 5
x = kontrolNoktasi(3, x, Y)
x += 5
local arena = platform(x, Y, 0, 30, 30, RENK.zemin)
local merkez = CFrame.new(arena.Position + Vector3.new(0, 2, 0))
parca({ Name = "Mil", Size = Vector3.new(2, 4, 2), CFrame = merkez, Color = Color3.fromRGB(40, 40, 40) })
local cubuk = lavYap(parca({ Name = "DonenCubuk", Size = Vector3.new(28, 1.5, 1.5), CFrame = merkez }))
local cubuk2 = lavYap(parca({ Name = "DonenCubuk2", Size = Vector3.new(1.5, 1.5, 28), CFrame = merkez }))
altin(arena.Position + Vector3.new(10, 3, 10))
altin(arena.Position + Vector3.new(-10, 3, -10))
x += 30

---------------------------------------------------------------------
-- SEVİYE 4: Kafes kuleye tırmanma
---------------------------------------------------------------------
x += 5
x = kontrolNoktasi(4, x, Y)
x += 4
platform(x, Y, 0, 10, 10, RENK.zemin)
local Y2 = Y + 30
parca({
	Name = "Kafes",
	Size = Vector3.new(2, 30, 2),
	Position = Vector3.new(x + 11, Y + 0.5 + 15, 0),
	Color = Color3.fromRGB(200, 200, 200),
}, "TrussPart")
altin(Vector3.new(x + 9, Y + 18, 0))
x += 12
platform(x, Y2, 0, 10, 10, RENK.zemin)
x += 10

---------------------------------------------------------------------
-- SEVİYE 5: Dar köprü ve inip çıkan lav blokları
---------------------------------------------------------------------
x += 4
x = kontrolNoktasi(5, x, Y2)
local kopruBas = x
platform(x, Y2, 0, 64, 2.5, RENK.platform)
for i = 1, 4 do
	local bx = kopruBas + i * 13
	local asagi = CFrame.new(bx, Y2 + 2.5, 0)
	local yukari = CFrame.new(bx, Y2 + 11, 0)
	local blok = lavYap(parca({ Name = "LavBlok", Size = Vector3.new(4, 4, 6), CFrame = yukari }))
	local tw = TweenService:Create(
		blok,
		TweenInfo.new(1.2, Enum.EasingStyle.Sine, Enum.EasingDirection.InOut, -1, true, 0.6),
		{ CFrame = asagi }
	)
	task.delay(i * 0.45, function() tw:Play() end)
	if i % 2 == 0 then altin(Vector3.new(bx + 6, Y2 + 3, 0)) end
end
x += 64

---------------------------------------------------------------------
-- BİTİŞ
---------------------------------------------------------------------
x += 3
local bitisAlani = platform(x, Y2, 0, 24, 24, RENK.zemin)
local bitis = parca({
	Name = "Bitis",
	Size = Vector3.new(8, 1, 8),
	Position = bitisAlani.Position + Vector3.new(0, 1, 0),
	Color = RENK.bitis,
	Material = Enum.Material.Neon,
})
yaziEkle(bitis, "🏆 BİTİŞ 🏆", RENK.bitis)
local isik = Instance.new("PointLight")
isik.Brightness = 3
isik.Range = 25
isik.Color = RENK.bitis
isik.Parent = bitis

local function tebrikGoster(oyuncu)
	local gui = Instance.new("ScreenGui")
	gui.Name = "Tebrik"
	gui.ResetOnSpawn = false
	local t = Instance.new("TextLabel")
	t.Size = UDim2.fromScale(0.6, 0.15)
	t.Position = UDim2.fromScale(0.2, 0.15)
	t.BackgroundColor3 = Color3.fromRGB(30, 30, 30)
	t.BackgroundTransparency = 0.3
	t.TextColor3 = RENK.bitis
	t.TextScaled = true
	t.Font = Enum.Font.FredokaOne
	t.Text = "TEBRİKLER! Parkuru bitirdin! +" .. AYAR.BITIS_ODULU .. " altın"
	Instance.new("UICorner").Parent = t
	t.Parent = gui
	gui.Parent = oyuncu:WaitForChild("PlayerGui")
	task.delay(5, function() gui:Destroy() end)
end

bitis.Touched:Connect(function(hit)
	local _, oyuncu = insansiBul(hit)
	if not oyuncu or bitirenler[oyuncu] then return end
	bitirenler[oyuncu] = true
	altinVer(oyuncu, AYAR.BITIS_ODULU)
	tebrikGoster(oyuncu)
	local ls = oyuncu:FindFirstChild("leaderstats")
	if ls then ls.Seviye.Value = 6 end
	kontrolNoktalari[6] = bitis.CFrame
	local karakter = oyuncu.Character
	local kok = karakter and karakter:FindFirstChild("HumanoidRootPart")
	if kok then
		local s = Instance.new("Sparkles")
		s.Parent = kok
	end
end)

---------------------------------------------------------------------
-- ATMOSFER
---------------------------------------------------------------------
Lighting.ClockTime = 18.3
local atm = Lighting:FindFirstChildOfClass("Atmosphere") or Instance.new("Atmosphere")
atm.Color = Color3.fromRGB(255, 160, 120)
atm.Decay = Color3.fromRGB(120, 50, 40)
atm.Density = 0.3
atm.Parent = Lighting

---------------------------------------------------------------------
-- ANİMASYONLAR (dönen çubuk + dönen altınlar)
---------------------------------------------------------------------
local aci = 0
RunService.Heartbeat:Connect(function(dt)
	aci += dt * AYAR.CUBUK_HIZI
	local cf = merkez * CFrame.Angles(0, aci, 0)
	cubuk.CFrame = cf
	cubuk2.CFrame = cf
	for _, a in ipairs(altinlar) do
		a.parca.CFrame = CFrame.new(a.merkez) * CFrame.Angles(0, aci * 2, 0)
	end
end)

print("Lav Parkuru hazır! " .. #altinlar .. " altın, 5 seviye.")
