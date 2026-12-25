using System;using System.Collections;using System.Collections.Concurrent;using System.Collections.Generic;using System.IO;using System.Linq;using System.Net;using System.Security.Cryptography;using System.Text;using System.Threading;using System.Web.Script.Serialization;
namespace AtlHelper{
// Remote control through the user's own Telegram bot. The PC only makes outgoing HTTPS calls; no port is opened.
// One phone only: whoever sends the code shown on the PC becomes the owner, every other sender is ignored.
class TgError:Exception{public int Code,Retry;public TgError(int c,string m,int r):base(m){Code=c;Retry=r;}}
static class Tg{
#if TEST
 static readonly string Root=Environment.GetEnvironmentVariable("HRA_TG")??"https://api.telegram.org/bot";
#else
 const string Root="https://api.telegram.org/bot";
#endif
 static Tg(){try{ServicePointManager.SecurityProtocol|=(SecurityProtocolType)3072;}catch{}ServicePointManager.Expect100Continue=false;ServicePointManager.DefaultConnectionLimit=8;}
 static JavaScriptSerializer J(){return new JavaScriptSerializer{MaxJsonLength=20000000};}
 public static IDictionary<string,object> D(object o){return o as IDictionary<string,object>;}
 public static object G(object o,string path){foreach(var k in path.Split('.')){var d=D(o);object v;if(d==null||!d.TryGetValue(k,out v))return null;o=v;}return o;}
 public static long L(object o){return o==null?0:Convert.ToInt64(o);}
 static object Send(HttpWebRequest q,byte[] body){try{using(var s=q.GetRequestStream())s.Write(body,0,body.Length);using(var r=q.GetResponse())return Read(r);}catch(WebException e){if(e.Response==null)throw new TgError(0,"ইন্টারনেট বা Telegram-এ যাওয়া যাচ্ছে না ("+e.Status+")",0);object o=null;int c=0;var h=e.Response as HttpWebResponse;if(h!=null)c=(int)h.StatusCode;try{o=Read(e.Response);}catch(TgError){throw;}catch{}throw new TgError(c,"Telegram: "+c,0);}}
 static object Read(WebResponse r){string t;using(var s=new StreamReader(r.GetResponseStream(),Encoding.UTF8))t=s.ReadToEnd();var o=J().DeserializeObject(t);if(!true.Equals(G(o,"ok")))throw new TgError((int)L(G(o,"error_code")),"Telegram: "+G(o,"description"),(int)L(G(o,"parameters.retry_after")));return G(o,"result");}
 static HttpWebRequest Rq(string token,string m,string type,int ms){var q=(HttpWebRequest)WebRequest.Create(Root+token+"/"+m);q.Method="POST";q.ContentType=type;q.Timeout=q.ReadWriteTimeout=ms;q.KeepAlive=false;return q;}
 public static object Call(string token,string m,object p,int ms=20000){return Send(Rq(token,m,"application/json; charset=utf-8",ms),Encoding.UTF8.GetBytes(J().Serialize(p)));}
 public static object File_(string token,string m,string field,long chat,string cap,string name,byte[] data){var b="hra"+Guid.NewGuid().ToString("N");var ms=new MemoryStream();Action<string> w=s=>{var x=Encoding.UTF8.GetBytes(s);ms.Write(x,0,x.Length);};foreach(var k in new[]{new[]{"chat_id",chat.ToString()},new[]{"caption",cap}})w("--"+b+"\r\nContent-Disposition: form-data; name=\""+k[0]+"\"\r\n\r\n"+k[1]+"\r\n");w("--"+b+"\r\nContent-Disposition: form-data; name=\""+field+"\"; filename=\""+name+"\"\r\nContent-Type: application/octet-stream\r\n\r\n");ms.Write(data,0,data.Length);w("\r\n--"+b+"--\r\n");return Send(Rq(token,m,"multipart/form-data; boundary="+b,90000),ms.ToArray());}
}
class Phone{
 class Out{public string Text;public string[][] Keys;public string File,Method,Field;public byte[] Data;public bool Menu;}
 public class Btn{public string Text,Data;}
 string token="";long owner,offset;string code="";int wrong;volatile bool on;int gen;readonly BlockingCollection<Out> outq=new BlockingCollection<Out>();readonly object lk=new object();
 // everything below runs on the listening thread
 public Action<string> Text=s=>{};public Action<string,string> Button=(a,n)=>{};public Action StopNow=()=>{};public Action Changed=()=>{};public Func<byte[]> Shot=()=>null;public Action<string> LogLine=s=>{};
 public string Bot="",State="বন্ধ";public string Code{get{return code;}}public bool Paired{get{return owner!=0;}}public bool On{get{return on;}}public bool HasToken{get{return token!="";}}
 public static readonly string[] Menu={"অবস্থা","সাহায্য","Monthly Process","থামান"};
 static string Num(int n){var b=new byte[4];var s="";using(var r=new RNGCryptoServiceProvider())while(s.Length<n){r.GetBytes(b);uint v=BitConverter.ToUInt32(b,0);if(v<4290000000)s+=(v%10).ToString();}return s;}
 public Phone(){var t=new Thread(Sender){IsBackground=true};t.Start();}
 public void Load(){try{var s=Data.Get("tgtoken","");if(s!="")token=Encoding.UTF8.GetString(ProtectedData.Unprotect(Convert.FromBase64String(s),null,DataProtectionScope.CurrentUser));}catch{token="";}long.TryParse(Data.Get("tgowner","0"),out owner);long.TryParse(Data.Get("tgoffset","0"),out offset);if(token!=""&&Data.Get("tgon","1")=="1")Start();}
 void Set(string k,string v){lock(Data.Set){Data.Set[k]=v;Data.Save();}}
 public void Connect(string t){t=t.Trim();if(!System.Text.RegularExpressions.Regex.IsMatch(t,@"^\d{6,}:[A-Za-z0-9_-]{30,}$"))throw new AtlError("Token ঠিক মনে হচ্ছে না। BotFather যে লম্বা লেখাটা দিয়েছে, পুরোটা বসান।");Stop();token=t;owner=0;offset=0;Set("tgtoken",Convert.ToBase64String(ProtectedData.Protect(Encoding.UTF8.GetBytes(t),null,DataProtectionScope.CurrentUser)));Set("tgowner","0");Set("tgoffset","0");Start();}
 public void Forget(){Stop();token="";owner=0;offset=0;Bot="";foreach(var k in new[]{"tgtoken","tgowner","tgoffset"})Set(k,"");St("বন্ধ");}
 public void Start(){if(token==""||on)return;on=true;Set("tgon","1");if(owner==0){code=Num(6);wrong=0;}int g=++gen;St("সংযোগ হচ্ছে…");new Thread(()=>Listen(g)){IsBackground=true}.Start();}
 public void Stop(){on=false;gen++;code="";Set("tgon","0");St("বন্ধ");}
 void St(string s){State=s;try{Changed();}catch{}}
 void Listen(int g){int bad=0;string tk=token;Func<bool> live=()=>on&&g==gen;while(live()){try{if(Bot==""||bad>0){Bot=""+Tg.G(Tg.Call(tk,"getMe",new Dictionary<string,object>()),"username");if(!live())return;St(owner!=0?"চালু":"মোবাইল যুক্ত হওয়ার অপেক্ষায়");bad=0;}
    var us=Tg.Call(tk,"getUpdates",new Dictionary<string,object>{{"offset",offset},{"timeout",25},{"allowed_updates",new[]{"message","callback_query"}}},45000) as object[]??new object[0];
    foreach(var u in us){if(!live())return;offset=Tg.L(Tg.G(u,"update_id"))+1;Set("tgoffset",offset.ToString());try{One(tk,u);}catch(TgError e){LogLine("মোবাইল: "+e.Message);}catch(Exception e){Data.Log(e.ToString());}}}
   catch(TgError e){if(!live())return;bad++;if(e.Code==401||e.Code==404){on=false;Bot="";St("Token ঠিক নেই, আবার বসান");return;}St(e.Code==409?"এই বট অন্য কোথাও চলছে":"সংযোগ নেই, আবার চেষ্টা হচ্ছে");int w=Math.Max(e.Retry,Math.Min(60,3*bad));for(int i=0;i<w*5&&live();i++)Thread.Sleep(200);}
   catch(Exception e){if(!live())return;bad++;Data.Log(e.ToString());Thread.Sleep(5000);}}}
 void One(string tk,object u){var m=Tg.G(u,"message");var q=Tg.G(u,"callback_query");long from=Tg.L(Tg.G(m??q,"from.id"));
  if(m!=null){if(""+Tg.G(m,"chat.type")!="private")return;var t=(""+Tg.G(m,"text")).Trim();
   if(owner==0){if(code!=""&&Txt.Digits(t)==code){owner=from;code="";Set("tgowner",owner.ToString());St("চালু");LogLine("মোবাইল যুক্ত হয়েছে");Say("যুক্ত হয়েছে ✅ এখন থেকে শুধু এই মোবাইলের কথা শুনব।\n\n"+Help,true);}else if(t!="/start"&&++wrong>=5){code=Num(6);wrong=0;St(State);}return;}
   if(from!=owner)return;
   var age=DateTime.UtcNow-new DateTime(1970,1,1).AddSeconds(Tg.L(Tg.G(m,"date")));if(age.TotalMinutes>10){Say("এই বার্তা পাঠানোর সময় কম্পিউটার বন্ধ ছিল, তাই চালাইনি। এখনো দরকার হলে আবার পাঠান:\n"+(t.Length>300?t.Substring(0,300):t));return;}
   if(t==""){Say("আমি শুধু লেখা বুঝি। ছবি, ভয়েস বা ফাইল নয়।");return;}
   if(IsStop(t)){StopNow();return;}Text(t);return;}
  if(q!=null){Tg.Call(tk,"answerCallbackQuery",new Dictionary<string,object>{{"callback_query_id",Tg.G(q,"id")}});if(from!=owner||owner==0)return;var d=(""+Tg.G(q,"data")).Split(':');if(d.Length!=2)return;
   lock(lk)if(askN!=""&&d[1]==askN){if(d[0]=="p"){var b=Shot();if(b==null)Say("পর্দার ছবি নেওয়া যায়নি।");else outq.Add(new Out{Text="ATL HR-এর পর্দা",Data=b,File="atlhr.png",Method="sendPhoto",Field="photo"});return;}ans=d[0]=="y";askN="";Monitor.PulseAll(lk);return;}
   Button(d[0],d[1]);}}
 public static bool IsStop(string t){t=t.Trim().TrimStart('/').ToLowerInvariant();return t=="থামান"||t=="থামাও"||t=="থামো"||t=="stop";}
 // ---- questions the worker thread waits for
 string askN="";bool ans;
 public bool Ask(string q,Func<bool> stopped){string n;lock(lk){n=askN=Num(8);ans=false;}Say(q+"\n\n(১০ মিনিটে উত্তর না দিলে \"না\" ধরা হবে)",false,new[]{"হ্যাঁ","y:"+n},new[]{"না","n:"+n},new[]{"পর্দা দেখুন","p:"+n});var end=DateTime.UtcNow.AddMinutes(10);
  lock(lk){while(askN==n){if(stopped()||!on||DateTime.UtcNow>end){askN="";if(DateTime.UtcNow>end)Say("উত্তর আসেনি, তাই \"না\" ধরে নিলাম।");return false;}Monitor.Wait(lk,300);}return ans;}}
 public string Nonce(){return Num(8);}
 public void Say(string t,bool menu=false,params string[][] keys){if(owner==0)return;while(t.Length>3900){int k=t.LastIndexOf('\n',3900);if(k<1000)k=3900;outq.Add(new Out{Text=t.Substring(0,k)});t=t.Substring(k);}outq.Add(new Out{Text=t,Keys=keys.Length==0?null:keys,Menu=menu});}
 public void SendFile(string path){outq.Add(new Out{Text=Path.GetFileName(path),Data=File.ReadAllBytes(path),File=Path.GetFileName(path),Method="sendDocument",Field="document"});}
 void Sender(){foreach(var o in outq.GetConsumingEnumerable())for(int i=0;i<5;i++){string tk=token;long to=owner;if(tk==""||to==0)break;try{if(o.Data!=null)Tg.File_(tk,o.Method,o.Field,to,o.Text,o.File,o.Data);else{var p=new Dictionary<string,object>{{"chat_id",to},{"text",o.Text}};
      if(o.Keys!=null)p["reply_markup"]=new Dictionary<string,object>{{"inline_keyboard",new object[]{o.Keys.Take(2).Select(Kb).ToArray()}.Concat(o.Keys.Skip(2).Select(k=>(object)new[]{Kb(k)})).ToArray()}};else if(o.Menu)p["reply_markup"]=new Dictionary<string,object>{{"keyboard",new object[]{Menu.Take(2).ToArray(),Menu.Skip(2).ToArray()}},{"resize_keyboard",true},{"is_persistent",true}};Tg.Call(tk,"sendMessage",p);}break;}
     catch(TgError e){if(e.Code==400||e.Code==401||e.Code==403){LogLine("মোবাইলে পাঠানো যায়নি: "+e.Message);break;}Thread.Sleep(1000*Math.Max(e.Retry,2+3*i));}catch(Exception e){Data.Log(e.ToString());break;}}}
 static Dictionary<string,object> Kb(string[] k){return new Dictionary<string,object>{{"text",k[0]},{"callback_data",k[1]}};}
 public const string Help="যেভাবে লিখবেন (প্রতি লাইনে একজন):\n\nলিভ\n0216 17 EL\n0219 23,24 CO 5,12   (শেষে extra duty)\n0117 23-27 অটো\n\nহাজিরা\nহাজিরা 7793 1,7,10-20 Scrap Scort\nlate 7793 5 NY\n\nলোন ফর্ম\nলোন 7420 7566 15000   (আবেদনকারী, গ্যারান্টর, টাকা)\nগ্যারান্টর না থাকলে: লোন 7420 - 15000\n\nMonthly Process, অবস্থা, থামান\n\nকাজ শুরুর আগে সব দেখিয়ে জিজ্ঞেস করব।";
}
}
