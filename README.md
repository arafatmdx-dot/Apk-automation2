# Multi Muse (test)
অনেকগুলো Muse account এক app-এ। প্রতিটা account app-এর মতো পুরো screen-এ খোলে, আর আলাদা profile-এ থাকে: login, cookie বা password এক account থেকে অন্যটায় যায় না।
- সব account পুরো পর্দার মেনুতে; চাইলে list আকারেও। ধরে টেনে সাজানো যায়।
- Muse থেকে link খুললে আলাদা ট্যাবে খোলে, এক চাপে Muse-এ ফেরা যায়।
- নতুন উত্তর এলে লাল চিহ্ন; সাপ্তাহিক limit-এর কত বাকি তা গোল দাগে (Muse-এর Usage পাতা একবার খুললে)।
- এক লেখা অনেক account-এ: app লেখা বসায়, Send মানুষ চাপে।
- একসাথে ২, ৪ বা ৮টা account চালু থাকে; দুটো split screen-এ দেখা যায়।
- Prompt library: ট্যাপ করলে পাতার লেখার ঘরে বসে।
- **PC mode**: site account-টাকে computer হিসেবে দেখে, কিন্তু পাতা ফোনের মাপে বসে; ⋮ → আরও থেকে বদলানো যায়।
- Password সেভ করা ঐচ্ছিক; ফোনে encrypted থাকে, আর যে site-এ সেভ করা শুধু সেখানেই বসে।
- **Backup**: account, login, সেভ করা password আর prompt একটা password-দেওয়া file-এ (AES-256-GCM)। নতুন ফোনে ফেরালে site তবু আবার login চাইতে পারে।
- তৈরি APK থাকে `release/MultiMuse.apk`-এ, virtual phone-এর পরীক্ষার ফল `test/result`-এ।
