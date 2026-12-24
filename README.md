# ATL HR Helper

ATL HR সফটওয়্যারে লিভ, হাজিরা, রোস্টার, স্যান্ডউইচ absent, Monthly Process আর লোন ফর্মের কাজ করার Windows প্রোগ্রাম (C# WinForms)। Claude বা ইন্টারনেট লাগে না।

**ডাউনলোড:** `release/ATL_HR_Helper.zip`

কর্মীদের নাম ও শিফটের তালিকা এখানে রাখা হয়নি। এখান থেকে নামালে একবার "৩. রোস্টার" পাতায় "এই মাসের শিফট মনে রাখুন" দিয়ে রোস্টার ফাইলটি দেখিয়ে দিন।

`src` মূল কোড, `data` লোন ফর্মের নমুনা, `build.sh` বানানোর কমান্ড।

```
ATL HR Helper: ব্যবহারের নিয়ম

শুরু
1. ZIP-এ ডান ক্লিক করে Extract All দিন। ফোল্ডারটি Desktop বা Documents-এ রাখুন।
2. ATL HR খুলে লগইন করুন, তারপর ATL_HR_Helper.exe চালান।
   Windows "protected your PC" দেখালে: More info > Run anyway।
3. Avro চালু থাকলে English মোডে রাখুন।
4. চলার সময় মাউস-কীবোর্ড ধরবেন না। থামাতে Esc চাপুন।

১. লিভ এন্ট্রি
   0216 17 EL
   0343 23-26 CO
   0343 1,7,8,9 CO     (1, 7, 8 আর 9 তারিখ আলাদা আলাদা)
   0117 23-27          (টাইপ না দিলে: Security/Guard/Helper = CO, অন্যরা CL, না থাকলে EL)
   Excel কলাম: ID, FROM, TO, TYPE

২. হাজিরা ঠিক
   7793 10-20 Scrap Scort
   0020 4,6-20 NY
   7793 1,7,8,9 Scrap Scort   (1, 7, 8 আর 9 তারিখ)
   NY-0073 1-20 NY 08-17   (নিজে টাইম দিতে চাইলে)
   Excel কলাম: ID, FROM, TO, REMARKS, IN, OUT
   টাইম: Security 06-18, G1 08-17, G2 09-18। B3/C4 হলে টাইম নিজে লিখবেন।
   Security ছাড়া অন্যদের KMC বাদ যায়।
   কাগজে Absent, W/R, G/H বা leave লেখা থাকলে এখানে লিখবেন না।

৩. রোস্টার
   আগের মাসের ফাইল + নতুন মাস + GH তারিখ দিন, "রোস্টার বানান" চাপুন।
   নতুন মাস শুরু হলে "এই মাসের শিফট মনে রাখুন" দিয়ে নতুন ফাইলটি একবার দেখিয়ে দিন।
   আপলোড নিজে করবেন: SELECT > ROSTER > মাস > IMPORT > INSERT TO DB

৪. স্যান্ডউইচ
   0338 8-10,12-15,17,19   (absent দিনগুলো লিখুন)
   ছুটির আগে ও পরে দুদিকেই absent হলে মাঝের R/GH-ও absent।

৫. Monthly Process
   সব কাজের শেষে একবার।

৬. লোন ফর্ম
   আবেদনকারীর আইডি দিন, গ্যারান্টর থাকলে তাঁর আইডিও, তারপর "ফর্ম বানান"।
   বেতন আসে PAYROLL > INCREMENT AND PROMOTION থেকে, আগের লোন PAYROLL > LOAN MANAGEMENT থেকে।
   প্রোগ্রাম এই দুই পেজ শুধু পড়ে, কোথাও Save/ADD চাপে না।
   সর্বোচ্চ লোন = বেতন x 12 x 20%
   Adjustment Date = শেষ কিস্তির মাস। এখনো চললে পাশে (Running) লেখা থাকে।
   ফর্ম জমা হয় Loan_Forms ফোল্ডারে। ৮ বা ১০ EMI নিজে বাছবেন।
   Application Date-এ ফর্ম পূরণের দিনের তারিখ নিজে বসে।
   Loan Amount লিখলে Deduction = Amount / EMI নিজে বসে, চাইলে বদলাবেন।

সমস্যা হলে: "৫. Monthly Process" পাতার "ঘর পরীক্ষা করুন" চাপুন।
ATL_HR_Helper_Data ফোল্ডারে diagnostic.txt তৈরি হবে।
```
