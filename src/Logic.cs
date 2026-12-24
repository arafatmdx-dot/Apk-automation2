using System;using System.Collections.Generic;using System.Globalization;using System.IO;using System.IO.Compression;using System.Linq;using System.Text;using System.Text.RegularExpressions;using System.Xml;
namespace AtlHelper{
public class AtlError:Exception{public AtlError(string m):base(m){}}
public class LeaveJob{public string Id;public DateTime From,To;public string Type="";public string Status="";public string Note="";public List<DateTime> Duty=new List<DateTime>();
 // extra-duty dates that belong to the days a..b: one per leave day when the counts match, else all of them
 public List<DateTime> DutyFor(DateTime a,DateTime b){return Duty.Count==Days?Duty.Skip((a-From).Days).Take((b-a).Days+1).ToList():Duty.ToList();}
 public string Reason{get{return Duty.Count==0?"":"Extra Duty: "+string.Join(", ",Duty.Select(d=>d.ToString("dd-MMM-yy",CultureInfo.InvariantCulture)));}}
 public int Days{get{return (To-From).Days+1;}}}
public class FixJob{public string Id;public DateTime From,To;public string Remarks="";public string In="",Out="";public string Filter="ABSENT";public string Status="";}
public static class Txt{
 public static string Digits(string s){if(s==null)return "";var b=new StringBuilder();foreach(var c in s){if(c>='\u09E6'&&c<='\u09EF')b.Append((char)('0'+(c-'\u09E6')));else if(c=='\u2013'||c=='\u2014'||c=='\u2212')b.Append('-');else b.Append(c);}return b.ToString();}
 public static bool IsId(string s){return Regex.IsMatch(s??"",@"^([A-Za-z]{2}-?)?\d{3,6}$");}
 public static string NormId(string s){s=Digits(s).Trim().ToUpperInvariant().Replace(" ","");var m=Regex.Match(s,@"^([A-Z]{2})-?(\d+)$");if(m.Success)return m.Groups[1].Value+"-"+m.Groups[2].Value.PadLeft(4,'0');if(Regex.IsMatch(s,@"^\d{1,4}$"))return s.PadLeft(4,'0');return s;}
 static readonly Dictionary<string,string> TypeMap=new Dictionary<string,string>(StringComparer.OrdinalIgnoreCase){{"CL","CL"},{"সিএল","CL"},{"EL","EL"},{"ইএল","EL"},{"SL","SL"},{"এসএল","SL"},{"CO","CO"},{"COFF","CO"},{"C-OFF","CO"},{"CF","CO"},{"সিও","CO"},{"সি-অফ","CO"},{"OL","OL"},{"ওএল","OL"},{"LWP","LWP"},{"HL","HL"},{"অটো",""},{"AUTO",""},{"CL/EL",""},{"EL/CL",""},{"",""}};
 public static bool TryType(string s,out string t){s=(s??"").Trim().Replace("সি অফ","সি-অফ").Replace("C OFF","COFF").Replace("c off","COFF");return TypeMap.TryGetValue(s,out t);}
 public static DateTime Date(string s,int y,int m){s=Digits(s).Trim();DateTime d;
  var x=Regex.Match(s,@"^(\d{1,2})(?:[/.\-](\d{1,2})(?:[/.\-](\d{2,4}))?)?$");
  if(x.Success){int dd=int.Parse(x.Groups[1].Value);int mm=x.Groups[2].Success?int.Parse(x.Groups[2].Value):m;int yy=x.Groups[3].Success?int.Parse(x.Groups[3].Value):y;if(yy<100)yy+=2000;
   if(mm<1||mm>12||dd<1||yy<2000||yy>2100||dd>DateTime.DaysInMonth(yy,mm))throw new AtlError("তারিখ ঠিক নেই: "+s);return new DateTime(yy,mm,dd);}
  double n;if(double.TryParse(s,NumberStyles.Float,CultureInfo.InvariantCulture,out n)&&n>40000&&n<80000)return DateTime.FromOADate(Math.Floor(n));
  if(DateTime.TryParseExact(s,new[]{"yyyy-MM-dd","d-MMM-yyyy","d-MMM-yy","d MMM yyyy","d MMMM yyyy","yyyy-MM-dd HH:mm:ss","d-MMM"},CultureInfo.InvariantCulture,DateTimeStyles.None,out d))return d;
  throw new AtlError("তারিখ বোঝা যাচ্ছে না: "+s);}
 // "1-3", "17", "4,6-20", "23/12-26/12"
 public static List<Tuple<DateTime,DateTime>> Ranges(string s,int y,int m){var r=new List<Tuple<DateTime,DateTime>>();
  foreach(var p in Digits(s).Split(new[]{','},StringSplitOptions.RemoveEmptyEntries)){var q=p.Trim();DateTime a,b;
   if(Regex.IsMatch(q,@"^\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?-\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?$")){var z=q.Split('-');b=Date(z[1],y,m);a=Date(z[0],b.Year,Regex.IsMatch(z[0],@"[/.]")?m:b.Month);}
   else a=b=Date(q,y,m);
   if(b<a)throw new AtlError("শেষ তারিখ শুরুর আগে: "+q);if((b-a).Days>60)throw new AtlError("৬০ দিনের বেশি: "+q);r.Add(Tuple.Create(a,b));}
  if(r.Count==0)throw new AtlError("তারিখ লেখা নেই");return r;}
 // the two date boxes: "1,7,8,9" (separate days), "10-20", or start + end
 public static List<Tuple<DateTime,DateTime>> Span(string a,string b,int y,int m){a=Regex.Replace(Digits(a).Trim(),@"\s*,\s*",",").Trim(',');b=(b??"").Trim();if(a=="")throw new AtlError("তারিখ লিখুন।");if(b=="")return Ranges(a,y,m);
  if(a.Contains(","))throw new AtlError("একাধিক তারিখ (যেমন 1,7,8,9) লিখলে শেষ তারিখের ঘর খালি রাখুন।");return new List<Tuple<DateTime,DateTime>>{Tuple.Create(Date(a,y,m),Date(b,y,m))};}
 static List<string> Tok(string line){line=Digits(line);
  line=Regex.Replace(line,@"\s*(থেকে|\bto\b)\s*","-",RegexOptions.IgnoreCase);line=Regex.Replace(line,@"\s*(তারিখ|\btarikh\b)","",RegexOptions.IgnoreCase);line=Regex.Replace(line,@"(?<=\d)\s*(,|\bar\b|\band\b|ও|এবং|আর)\s*(?=\d)",",",RegexOptions.IgnoreCase);line=Regex.Replace(line,@"(\d)\s+-\s+(\d)","$1-$2");line=Regex.Replace(line,@",\s+",",");line=line.Replace("সি অফ","CO");
  return line.Split(new[]{' ','\t'},StringSplitOptions.RemoveEmptyEntries).ToList();}
 static readonly string DateRx=@"^\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?(-\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?)?(,\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?(-\d{1,2}([/.]\d{1,2}([/.]\d{2,4})?)?)?)*$";
 public static List<LeaveJob> LeaveLine(string line,int y,int m){var t=Tok(line);if(t.Count<2)throw new AtlError("এভাবে লিখুন: 0216 17 EL");if(!IsId(t[0]))throw new AtlError("আইডি ঠিক নেই: "+t[0]);
  if(!Regex.IsMatch(t[1],DateRx))throw new AtlError("তারিখ ঠিক নেই: "+t[1]);string ty="";var du=new List<DateTime>();if(t.Count>3&&Regex.IsMatch(t[t.Count-1],DateRx)){du=Dates(t[t.Count-1],y,m);t.RemoveAt(t.Count-1);t=t.Take(2).Concat(t.Skip(2).Where(q=>!Regex.IsMatch(q,"^(extra|duty|ed|extraduty|remarks?|:)$",RegexOptions.IgnoreCase))).ToList();}if(t.Count>2&&!TryType(string.Join(" ",t.Skip(2)),out ty))throw new AtlError("টাইপ ঠিক নেই: "+string.Join(" ",t.Skip(2)));
  return WithDuty(Ranges(t[1],y,m).Select(r=>new LeaveJob{Id=NormId(t[0]),From=r.Item1,To=r.Item2,Type=ty}).ToList(),du);}
 public static List<DateTime> Dates(string s,int y,int m){if(string.IsNullOrWhiteSpace(s))return new List<DateTime>();return Span(s,"",y,m).SelectMany(r=>Enumerable.Range(0,(r.Item2-r.Item1).Days+1).Select(i=>r.Item1.AddDays(i))).Distinct().ToList();}
 // shares the extra-duty dates among the leaves; only a CO can carry them
 public static List<LeaveJob> WithDuty(List<LeaveJob> js,List<DateTime> du){if(du.Count==0)return js;foreach(var j in js)if(j.Type!="CO"&&j.Type!="")throw new AtlError("Extra duty তারিখ শুধু CO-র জন্য, এখানে টাইপ "+j.Type+"।");int n=js.Sum(j=>j.Days),k=0;foreach(var j in js){j.Type="CO";j.Duty=n==du.Count?du.Skip(k).Take(j.Days).ToList():du.ToList();k+=j.Days;}return js;}
 public static string Time(string s){s=Digits(s).Trim();if(s=="")return "";double f;if(double.TryParse(s,NumberStyles.Float,CultureInfo.InvariantCulture,out f)&&f>0&&f<1){var ts=TimeSpan.FromMinutes(Math.Round(f*1440));return ts.Hours.ToString("00")+":"+ts.Minutes.ToString("00");}
  var x=Regex.Match(s,@"^(\d{1,2})(?:[:.]?(\d{2}))?(?::\d{2})?$");int h=x.Success?int.Parse(x.Groups[1].Value):99,mi=x.Success&&x.Groups[2].Success?int.Parse(x.Groups[2].Value):0;if(h>23||mi>59)throw new AtlError("টাইম ঠিক নেই: "+s);return h.ToString("00")+":"+mi.ToString("00");}
 public static List<FixJob> FixLine(string line,int y,int m){var t=Tok(line);if(t.Count<2)throw new AtlError("এভাবে লিখুন: 7793 10-20 Scrap Scort");if(!IsId(t[0]))throw new AtlError("আইডি ঠিক নেই: "+t[0]);if(!Regex.IsMatch(t[1],DateRx))throw new AtlError("তারিখ ঠিক নেই: "+t[1]);
  string i="",o="";var rest=t.Skip(2).ToList();if(rest.Count>0){var x=Regex.Match(rest[rest.Count-1],@"^(\d{1,2}(?::\d{2})?)-(\d{1,2}(?::\d{2})?)$");if(x.Success){i=Time(x.Groups[1].Value);o=Time(x.Groups[2].Value);rest.RemoveAt(rest.Count-1);}}
  return Ranges(t[1],y,m).Select(r=>new FixJob{Id=NormId(t[0]),From=r.Item1,To=r.Item2,Remarks=string.Join(" ",rest),In=i,Out=o}).ToList();}
}
public static class Import{
 static string K(string s){return Regex.Replace((s??"").ToUpperInvariant(),@"[\s._:]","");}
 static int Col(string[] h,params string[] n){for(int i=0;i<h.Length;i++)if(n.Contains(K(h[i])))return i;return -1;}
 static readonly string[] ID={"ID","CODE","CODENO","EMPCODE","EMPID","EMPLOYEEID","আইডি"},FR={"FROM","START","STARTDATE","FROMDATE","DATE","DATES","তারিখ","শুরু"},TO={"TO","END","ENDDATE","TODATE","শেষ"},TY={"TYPE","LEAVETYPE","LEAVE","টাইপ"},RE={"REMARKS","REMARK","COMMENT","মন্তব্য","রিমার্কস"},ED={"EXTRADUTY","EXTRADUTYDATE","DUTY","DUTYDATE","REMARKS","REMARK","REASON"},IN={"IN","INTIME","TIMEIN"},OU={"OUT","OUTTIME","TIMEOUT"};
 static string G(string[] r,int c){return c>=0&&c<r.Length?(r[c]??"").Trim():"";}
 static int Header(List<string[]> g){for(int i=0;i<Math.Min(10,g.Count);i++)if(Col(g[i],ID)>=0&&Col(g[i],FR)>=0)return i;return -1;}
 static IEnumerable<Tuple<DateTime,DateTime>> Dates(string f,string t,int y,int m){if(t==""||t==f){double n;if(double.TryParse(f,NumberStyles.Float,CultureInfo.InvariantCulture,out n)&&n>40000){var d=Txt.Date(f,y,m);return new[]{Tuple.Create(d,d)};}
   if(Regex.IsMatch(f,@"^\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}$|^\d{4}-|[A-Za-z]")){var d=Txt.Date(f,y,m);return new[]{Tuple.Create(d,d)};}return Txt.Ranges(f.Replace(" ",""),y,m);}
  var a=Txt.Date(f,y,m);var b=Txt.Date(t,y,m);if(b<a)throw new AtlError("শেষ তারিখ শুরুর আগে");if((b-a).Days>60)throw new AtlError("৬০ দিনের বেশি");return new[]{Tuple.Create(a,b)};}
 static List<DateTime> Duty(string s,int y,int m){double n;return double.TryParse(s,NumberStyles.Float,CultureInfo.InvariantCulture,out n)&&n>40000||Regex.IsMatch(s,"[A-Za-z]")&&!s.Contains(",")?new List<DateTime>{Txt.Date(s,y,m)}:Txt.Dates(s,y,m);}
 public static List<LeaveJob> Leaves(List<string[]> g,int y,int m,List<string> err){int h=Header(g);var o=new List<LeaveJob>();int ci=0,cf=1,ct=2,cy=3,cd=4;if(h>=0){cd=Col(g[h],ED);ci=Col(g[h],ID);cf=Col(g[h],FR);ct=Col(g[h],TO);cy=Col(g[h],TY);}
  for(int i=h+1;i<g.Count;i++){var r=g[i];if(r.All(x=>string.IsNullOrWhiteSpace(x)))continue;try{var id=Txt.NormId(G(r,ci));if(!Txt.IsId(id))throw new AtlError("আইডি ঠিক নেই: "+G(r,ci));string ty;if(!Txt.TryType(G(r,cy),out ty))throw new AtlError("টাইপ ঠিক নেই: "+G(r,cy));
    o.AddRange(Txt.WithDuty(Dates(G(r,cf),G(r,ct),y,m).Select(d=>new LeaveJob{Id=id,From=d.Item1,To=d.Item2,Type=ty}).ToList(),Duty(G(r,cd),y,m)));}catch(AtlError e){err.Add("সারি "+(i+1)+": "+e.Message);}}return o;}
 public static List<FixJob> Fixes(List<string[]> g,int y,int m,List<string> err){int h=Header(g);var o=new List<FixJob>();int ci=0,cf=1,ct=2,cr=3,cn=4,cu=5;if(h>=0){ci=Col(g[h],ID);cf=Col(g[h],FR);ct=Col(g[h],TO);cr=Col(g[h],RE);cn=Col(g[h],IN);cu=Col(g[h],OU);}
  for(int i=h+1;i<g.Count;i++){var r=g[i];if(r.All(x=>string.IsNullOrWhiteSpace(x)))continue;try{var id=Txt.NormId(G(r,ci));if(!Txt.IsId(id))throw new AtlError("আইডি ঠিক নেই: "+G(r,ci));string a=Txt.Time(G(r,cn)),b=Txt.Time(G(r,cu));if((a=="")!=(b==""))throw new AtlError("IN আর OUT দুটোই লিখুন, নাহলে দুটোই খালি রাখুন");
    foreach(var d in Dates(G(r,cf),G(r,ct),y,m))o.Add(new FixJob{Id=id,From=d.Item1,To=d.Item2,Remarks=G(r,cr),In=a,Out=b});}catch(AtlError e){err.Add("সারি "+(i+1)+": "+e.Message);}}return o;}
}
public class Roster{ // Codes[0] = day 1
 public class Row{public string Id,Name;public string[] Codes;}
 public int Year,Month;public List<Row> Rows=new List<Row>();
 static int DayNo(string s){s=(s??"").Trim();var x=Regex.Match(s,@"^(\d{1,2})(\.0+)?(-[A-Za-z]{3})?$");return x.Success?int.Parse(x.Groups[1].Value):-1;}
 public static Roster Parse(List<string[]> g,int y,int m){int hr=-1,c1=-1,n=0;for(int i=0;i<Math.Min(12,g.Count)&&hr<0;i++)for(int c=0;c<g[i].Length;c++)if(DayNo(g[i][c])==1){int k=1;while(c+k<g[i].Length&&DayNo(g[i][c+k])==k+1)k++;if(k>=28){hr=i;c1=c;n=k;break;}}
  if(hr<0)throw new AtlError("ফাইলে ১ থেকে ২৮+ তারিখের সারি পাওয়া যায়নি। এটা কি রোস্টার ফাইল?");var o=new Roster{Year=y,Month=m};
  for(int i=hr+1;i<g.Count;i++){var r=g[i];int ic=-1;for(int c=0;c<c1&&c<r.Length;c++)if(Regex.IsMatch((r[c]??"").Trim(),@"^[A-Za-z]{2}-\d{3,6}$")){ic=c;break;}if(ic<0)continue;
   o.Rows.Add(new Row{Id=r[ic].Trim().ToUpperInvariant(),Name=ic+1<c1&&ic+1<r.Length?(r[ic+1]??"").Trim():"",Codes=Enumerable.Range(0,n).Select(k=>c1+k<r.Length?(r[c1+k]??"").Trim().ToUpperInvariant():"").ToArray()});}
  if(o.Rows.Count==0)throw new AtlError("ফাইলে কোনো আইডি পাওয়া যায়নি (OY-0012 এমন)।");return o;}
 public static bool IsGuard(Row r){return r.Codes.Count(c=>c=="S1"||c=="S2")>r.Codes.Length/2;}
 public static string Base(Row r){var q=r.Codes.Where(c=>c!=""&&c!="R"&&c!="GH").GroupBy(c=>c).OrderByDescending(x=>x.Count()).FirstOrDefault();return q==null?"G2":q.Key;}
 public static Roster Next(Roster s,int y,int m,ICollection<int> gh,IDictionary<string,DayOfWeek> rest,ICollection<string> ghAlso,Roster special,List<string> log){
  int n=s.Rows[0].Codes.Length,dim=DateTime.DaysInMonth(y,m);var rc=new List<int>();for(int d=0;d<n;d++)if(s.Rows.Count(r=>r.Codes[d]=="R")*3>=s.Rows.Count(r=>!IsGuard(r))&&s.Rows.Any(r=>r.Codes[d]=="R"))rc.Add(d);
  if(rc.Count<4||rc.Count>5||Enumerable.Range(1,rc.Count-1).Any(i=>rc[i]-rc[i-1]!=7))throw new AtlError("আগের ফাইলে সাপ্তাহিক R-এর কলাম ঠিকমতো পাওয়া গেল না।");
  log.Add("আগের ফাইলে R ছিল: "+string.Join(", ",rc.Select(x=>x+1)));var o=new Roster{Year=y,Month=m};var sp=special==null?new Dictionary<string,Row>():special.Rows.GroupBy(r=>r.Id).ToDictionary(x=>x.Key,x=>x.First());
  foreach(var r in s.Rows){bool guard=IsGuard(r)&&!ghAlso.Contains(r.Id);var bs=Base(r);
   // yesterday's GH is not carried over: the person gets the usual code back
   var src=r.Codes.Select(c=>c=="GH"?bs:c).ToArray();var work=new Queue<string>(Enumerable.Range(0,n).Where(d=>!rc.Contains(d)).Select(d=>src[d]));var restv=new Queue<string>(rc.Select(d=>src[d]));string lastW=bs,lastR=src[rc[rc.Count-1]];var c2=new string[dim];
   for(int d=1;d<=dim;d++){if(new DateTime(y,m,d).DayOfWeek==DayOfWeek.Friday){if(restv.Count>0)lastR=restv.Dequeue();c2[d-1]=lastR;}else{if(work.Count>0)lastW=work.Dequeue();c2[d-1]=lastW;}}
   Row z;if(sp.TryGetValue(r.Id,out z)){if(z.Codes.Length!=dim)throw new AtlError("আলাদা শিটে "+z.Codes.Length+" দিন আছে, কিন্তু মাসে "+dim+" দিন।");Array.Copy(z.Codes,c2,dim);log.Add(r.Id+": আলাদা শিট থেকে নেওয়া");sp.Remove(r.Id);}
   DayOfWeek w;if(rest.TryGetValue(r.Id,out w))for(int d=1;d<=dim;d++){bool on=new DateTime(y,m,d).DayOfWeek==w;c2[d-1]=on?"R":(c2[d-1]=="R"?bs:c2[d-1]);}
   if(!guard)foreach(var d in gh)if(d>=1&&d<=dim&&c2[d-1]!="R")c2[d-1]="GH";
   o.Rows.Add(new Row{Id=r.Id,Name=r.Name,Codes=c2});
   var odd=Enumerable.Range(1,dim).Where(d=>c2[d-1]=="R"&&!rest.ContainsKey(r.Id)&&new DateTime(y,m,d).DayOfWeek!=DayOfWeek.Friday).ToList();if(odd.Count>0)log.Add(r.Id+": শুক্রবার ছাড়া R আছে "+string.Join(", ",odd)+" তারিখে, দেখে নিন");}
  foreach(var k in sp.Keys)log.Add(k+": আলাদা শিটে আছে, কিন্তু মূল রোস্টারে নেই (যোগ করা হয়নি)");return o;}
 // off days lying between two absences -> absent
 public static List<int> Sandwich(string[] codes,ICollection<int> absent){var o=new List<int>();int n=codes.Length;Func<int,bool> off=d=>codes[d-1]=="R"||codes[d-1]=="GH";
  for(int d=1;d<=n;d++)if(off(d)){int a=d-1;while(a>=1&&off(a))a--;int b=d+1;while(b<=n&&off(b))b++;if(a>=1&&b<=n&&absent.Contains(a)&&absent.Contains(b))o.Add(d);}return o;}
}
public static class Xlsx{ // small reader/writer, no Excel needed
 public static int ColNo(string r){int n=0;foreach(var c in r)if(c>='A'&&c<='Z')n=n*26+c-'A'+1;else break;return n-1;}
 static XmlDocument X(ZipArchive z,string n){var e=z.GetEntry(n);if(e==null)return null;var d=new XmlDocument{XmlResolver=null};using(var s=e.Open())d.Load(s);return d;}
 public static List<string> Sheets(string f){using(var z=ZipFile.OpenRead(f))return X(z,"xl/workbook.xml").GetElementsByTagName("sheet").Cast<XmlElement>().Select(e=>e.GetAttribute("name")).ToList();}
 public static List<string[]> Read(string f,string prefer){using(var fs=new FileStream(f,FileMode.Open,FileAccess.Read,FileShare.ReadWrite))using(var z=new ZipArchive(fs,ZipArchiveMode.Read)){var wb=X(z,"xl/workbook.xml");if(wb==null)throw new AtlError("এটা ঠিক .xlsx ফাইল নয়।");var rel=X(z,"xl/_rels/workbook.xml.rels");
   var sh=wb.GetElementsByTagName("sheet").Cast<XmlElement>().ToList();var pick=sh.FirstOrDefault(s=>string.Equals(s.GetAttribute("name"),prefer,StringComparison.OrdinalIgnoreCase))??sh[0];var rid=pick.GetAttribute("id","http://schemas.openxmlformats.org/officeDocument/2006/relationships");
   var t=rel.DocumentElement.ChildNodes.OfType<XmlElement>().First(e=>e.GetAttribute("Id")==rid).GetAttribute("Target");t=t.StartsWith("/")?t.Substring(1):"xl/"+t;var ss=new List<string>();var sd=X(z,"xl/sharedStrings.xml");
   if(sd!=null)foreach(var si in sd.DocumentElement.ChildNodes.OfType<XmlElement>())ss.Add(string.Concat(si.GetElementsByTagName("t").Cast<XmlElement>().Where(e=>e.ParentNode.LocalName!="rPh").Select(e=>e.InnerText)));
   var o=new List<string[]>();foreach(var r in X(z,t).GetElementsByTagName("row").Cast<XmlElement>()){int ri;if(int.TryParse(r.GetAttribute("r"),out ri))while(o.Count<ri-1)o.Add(new string[0]);var l=new List<string>();foreach(var c in r.ChildNodes.OfType<XmlElement>().Where(e=>e.LocalName=="c")){int k=c.HasAttribute("r")?ColNo(c.GetAttribute("r")):l.Count;while(l.Count<=k)l.Add("");var v=c.ChildNodes.OfType<XmlElement>().FirstOrDefault(e=>e.LocalName=="v");var ty=c.GetAttribute("t");
      l[k]=ty=="s"&&v!=null?ss[int.Parse(v.InnerText)]:ty=="inlineStr"?string.Concat(c.GetElementsByTagName("t").Cast<XmlElement>().Select(e=>e.InnerText)):v!=null?v.InnerText:"";}o.Add(l.ToArray());}return o;}}
 static string E(string s){return System.Security.SecurityElement.Escape(s??"");}
 static string Cn(int i){string s="";i++;while(i>0){i--;s=(char)('A'+i%26)+s;i/=26;}return s;}
 public static void Write(string f,string sheet,List<string[]> g,double[] w){if(File.Exists(f))File.Delete(f);using(var z=ZipFile.Open(f,ZipArchiveMode.Create)){Action<string,string> put=(n,x)=>{using(var s=new StreamWriter(z.CreateEntry(n).Open(),new UTF8Encoding(false)))s.Write("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"+x);};string N="http://schemas.openxmlformats.org/";
   put("[Content_Types].xml","<Types xmlns=\""+N+"package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>");
   put("_rels/.rels","<Relationships xmlns=\""+N+"package/2006/relationships\"><Relationship Id=\"rId1\" Type=\""+N+"officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
   put("xl/workbook.xml","<workbook xmlns=\""+N+"spreadsheetml/2006/main\" xmlns:r=\""+N+"officeDocument/2006/relationships\"><sheets><sheet name=\""+E(sheet)+"\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
   put("xl/_rels/workbook.xml.rels","<Relationships xmlns=\""+N+"package/2006/relationships\"><Relationship Id=\"rId1\" Type=\""+N+"officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\""+N+"officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>");
   put("xl/styles.xml","<styleSheet xmlns=\""+N+"spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"3\"><xf/><xf fontId=\"1\" applyFont=\"1\"/><xf numFmtId=\"49\" applyNumberFormat=\"1\"/></cellXfs></styleSheet>");
   var b=new StringBuilder("<worksheet xmlns=\""+N+"spreadsheetml/2006/main\"><cols>");int nc=g.Max(r=>r.Length);for(int i=0;i<nc;i++)b.Append("<col min=\""+(i+1)+"\" max=\""+(i+1)+"\" width=\""+w[Math.Min(i,w.Length-1)].ToString(CultureInfo.InvariantCulture)+"\" customWidth=\"1\""+(sheet=="ROSTER"?"":" style=\"2\"")+"/>");b.Append("</cols><sheetData>");
   for(int r=0;r<g.Count;r++){b.Append("<row r=\""+(r+1)+"\">");for(int c=0;c<g[r].Length;c++){int num;string v=g[r][c];if(r==0&&int.TryParse(v,out num))b.Append("<c r=\""+Cn(c)+(r+1)+"\" s=\"1\"><v>"+num+"</v></c>");else b.Append("<c r=\""+Cn(c)+(r+1)+"\" t=\"inlineStr\" s=\""+(r==0?1:2)+"\"><is><t>"+E(v)+"</t></is></c>");}b.Append("</row>");}
   put("xl/worksheets/sheet1.xml",b.Append("</sheetData></worksheet>").ToString());}}
}
public static class Xls{ // .xls through the Excel installed on the PC
 static object App(){var t=Type.GetTypeFromProgID("Excel.Application");if(t==null)throw new AtlError("এই কম্পিউটারে Excel পাওয়া যায়নি। ফাইলটি .xlsx করে দিন।");return Activator.CreateInstance(t);}
 static object Get(object o,string n,params object[] a){return o.GetType().InvokeMember(n,System.Reflection.BindingFlags.GetProperty,null,o,a,CultureInfo.GetCultureInfo("en-US"));}
 static object Call(object o,string n,params object[] a){return o.GetType().InvokeMember(n,System.Reflection.BindingFlags.InvokeMethod,null,o,a,CultureInfo.GetCultureInfo("en-US"));}
 static void Set(object o,string n,object v){o.GetType().InvokeMember(n,System.Reflection.BindingFlags.SetProperty,null,o,new[]{v},CultureInfo.GetCultureInfo("en-US"));}
 static object Sheet(object wb,string prefer){var ws=Get(wb,"Worksheets");int n=Convert.ToInt32(Get(ws,"Count"));for(int i=1;i<=n;i++){var s=Get(ws,"Item",i);if(string.Equals((string)Get(s,"Name"),prefer,StringComparison.OrdinalIgnoreCase))return s;}return Get(ws,"Item",1);}
 static List<string[]> Grid(object sh){var ur=Get(sh,"UsedRange");int r0=Convert.ToInt32(Get(ur,"Row")),c0=Convert.ToInt32(Get(ur,"Column")),nr=Convert.ToInt32(Get(Get(ur,"Rows"),"Count")),nc=Convert.ToInt32(Get(Get(ur,"Columns"),"Count"));var a=Get(ur,"Value2") as Array;var o=new List<string[]>();for(int i=1;i<r0;i++)o.Add(new string[0]);
  for(int i=1;i<=nr;i++){var l=new string[c0-1+nc];for(int j=0;j<l.Length;j++){object v=j<c0-1?null:a==null?Get(ur,"Value2"):a.GetValue(i,j-c0+2);l[j]=v==null?"":v is double?((double)v).ToString("R",CultureInfo.InvariantCulture):v.ToString();}o.Add(l);}return o;}
 static T With<T>(Func<object,T> f){var x=App();try{Set(x,"DisplayAlerts",false);Set(x,"Visible",false);return f(x);}catch(System.Reflection.TargetInvocationException e){throw new AtlError("Excel: "+(e.InnerException??e).Message);}finally{try{Call(x,"Quit");}catch{}System.Runtime.InteropServices.Marshal.FinalReleaseComObject(x);GC.Collect();GC.WaitForPendingFinalizers();}}
 public static List<string[]> Read(string f,string prefer){return With(x=>{var wb=Call(Get(x,"Workbooks"),"Open",f,0,true);var g=Grid(Sheet(wb,prefer));Call(wb,"Close",false);return g;});}
 // Copies the old roster (keeps its look) and writes the new month's codes into it.
 public static void SaveRoster(string src,string dst,Roster n){With(x=>{var wb=Call(Get(x,"Workbooks"),"Open",src,0,true);var sh=Sheet(wb,"ROSTER");var g=Grid(sh);int hr=-1,c1=-1;for(int i=0;i<Math.Min(12,g.Count)&&hr<0;i++)for(int c=0;c+27<g[i].Length;c++)if(g[i][c].Trim()=="1"&&g[i][c+1].Trim()=="2"&&g[i][c+27].Trim()=="28"){hr=i;c1=c;break;}
   if(hr<0)throw new AtlError("রোস্টারের তারিখের সারি পাওয়া যায়নি।");int old=28;while(c1+old<g[hr].Length&&g[hr][c1+old].Trim()==(old+1).ToString())old++;int dim=n.Rows[0].Codes.Length;var cells=Get(sh,"Cells");var cols=Get(sh,"Columns");
   for(int k=old;k<dim;k++)Call(Get(cols,"Item",c1+k),"Copy",Get(cols,"Item",c1+k+1));for(int k=old;k>dim;k--)Call(Get(cols,"Item",c1+k),"Delete");
   for(int d=1;d<=dim;d++)Set(Get(cells,"Item",hr+1,c1+d),"Value2",(double)d);var by=n.Rows.ToDictionary(r=>r.Id);
   for(int i=hr+1;i<g.Count;i++){var id=g[i].Take(c1).Select(v=>v.Trim().ToUpperInvariant()).FirstOrDefault(v=>by.ContainsKey(v));if(id==null)continue;var a=new object[1,dim];for(int d=0;d<dim;d++)a[0,d]=by[id].Codes[d];Set(Get(sh,"Range",Get(cells,"Item",i+1,c1+1),Get(cells,"Item",i+1,c1+dim)),"Value2",a);}
   var ws=Get(wb,"Worksheets");for(int i=Convert.ToInt32(Get(ws,"Count"));i>=1;i--){var s=Get(ws,"Item",i);if((string)Get(s,"Name")!=(string)Get(sh,"Name"))Call(s,"Delete");}Set(sh,"Name","ROSTER");
   Call(wb,"SaveAs",dst,56);Call(wb,"Close",false);return 0;});}
}
public static class Files{
 public static List<string[]> Read(string f,string prefer){if(Path.GetExtension(f).ToLowerInvariant()==".xlsx"||Path.GetExtension(f).ToLowerInvariant()==".xlsm")return Xlsx.Read(f,prefer);
  if(Path.GetExtension(f).ToLowerInvariant()==".csv")return File.ReadAllLines(f).Select(l=>l.Split(',').Select(x=>x.Trim('"',' ')).ToArray()).ToList();return Xls.Read(f,prefer);}
 public static List<string[]> RosterGrid(Roster r){var g=new List<string[]>{new[]{"Code","Name"}.Concat(Enumerable.Range(1,r.Rows[0].Codes.Length).Select(i=>i.ToString())).ToArray()};g.AddRange(r.Rows.Select(x=>new[]{x.Id,x.Name}.Concat(x.Codes).ToArray()));return g;}
 public static string SaveRoster(string src,string dst,Roster r){bool xls=Path.GetExtension(src).ToLowerInvariant()==".xls"&&Type.GetTypeFromProgID("Excel.Application")!=null;dst=Path.ChangeExtension(dst,xls?".xls":".xlsx");if(xls)Xls.SaveRoster(src,dst,r);else Xlsx.Write(dst,"ROSTER",RosterGrid(r),new[]{10.0,30,5});return dst;}
}
public static class Rules{
 public static string LeaveType(string dept,string desig,decimal? cl,decimal? el,int days,string asked,out string note,decimal? sl=null){note="";string d=(dept??"").ToUpperInvariant(),g=(desig??"").ToUpperInvariant();
  if(asked!=""){if(asked=="CL"&&cl!=null&&cl<days){note="CL ব্যালেন্স "+cl+", লাগবে "+days;return null;}if(asked=="SL"&&sl!=null&&sl<days){note="SL ব্যালেন্স "+sl+", লাগবে "+days;return null;}if(asked=="EL"&&el!=null&&el<days){note="EL ব্যালেন্স "+el+", লাগবে "+days;return null;}return asked;}
  if(d.Contains("SECURITY")||g.Contains("GUARD")||g.Contains("HELPER"))return "CO";
  if(d==""&&g==""){note="বিভাগ/পদ পড়া যায়নি, টাইপ নিজে লিখুন";return null;}if(cl==null||el==null){note="ব্যালেন্স পড়া যায়নি, টাইপ নিজে লিখুন";return null;}
  if(el>=days)return "EL";if(cl>=days)return "CL";note="ব্যালেন্স নেই (CL "+cl+", EL "+el+", লাগবে "+days+")";return null;}
 // the days of j that pass "keep", joined back into date ranges
 public static List<LeaveJob> Split(LeaveJob j,Func<DateTime,bool> keep){var o=new List<LeaveJob>();for(var d=j.From;d<=j.To;d=d.AddDays(1)){if(!keep(d))continue;var l=o.Count>0?o[o.Count-1]:null;if(l!=null&&l.To.AddDays(1)==d)l.To=d;else o.Add(new LeaveJob{Id=j.Id,From=d,To=d,Type=j.Type});}foreach(var x in o)x.Duty=j.DutyFor(x.From,x.To);return o;}
 public static bool IsDup(string msg){var m=(msg??"").ToUpperInvariant();return Regex.IsMatch(m,@"\bALREADY\b|\bDUPLICATE\b|\bEXISTS?\b")&&!Regex.IsMatch(m,@"\bNOT\b");}
 public static bool Times(string dept,string shift,out string i,out string o,out string note){note="";i=o="";if((dept??"").ToUpperInvariant().Contains("SECURITY")){i="06:00";o="18:00";return true;}
  if(shift=="G1"){i="08:00";o="17:00";return true;}if(shift=="G2"||shift==""||shift==null){i="09:00";o="18:00";return true;}note="শিফট "+shift+"-এর টাইম জানা নেই, IN/OUT নিজে লিখুন";return false;}
}// ---- loan form
public class Person{public string Id="",Name="",Dept="",Desig="",Active="",Type="";public DateTime? Join;public decimal? Gross;}
public class Loan{public string Id;public DateTime Start;public decimal Amount;public int Term;public string Adj=null;
 public DateTime End{get{return Start.AddMonths(Math.Max(1,Term)-1);}}
 // rows of the LOAN page list: [hidden key] | Date | Emp. ID | Name | Amount | Interest | Net Pay | Term ... (found by the ID column, not by position)
 public static List<Loan> Parse(IEnumerable<string[]> rows){var o=new List<Loan>();foreach(var r in rows){int c=Array.FindIndex(r,x=>Regex.IsMatch(x,@"^[A-Z]{2}-\d+$"));DateTime d;decimal a,n;if(c<1||c+5>=r.Length||!DateTime.TryParseExact(r[c-1].Replace(" ",""),new[]{"d-MMM-yyyy","d-MMM-yy","d-MM-yyyy"},CultureInfo.InvariantCulture,DateTimeStyles.None,out d)||!decimal.TryParse(r[c+2],NumberStyles.Any,CultureInfo.InvariantCulture,out a)||!decimal.TryParse(r[c+5],NumberStyles.Any,CultureInfo.InvariantCulture,out n)||a<=0||n<1||n>120)throw new AtlError("লোনের তালিকার সারি বোঝা যাচ্ছে না: "+string.Join(" | ",r));o.Add(new Loan{Id=r[c],Start=d,Amount=a,Term=(int)Math.Ceiling(n)});}return o;}
 // typed by hand: "50000 Dec-2025", one per line
 public static List<Loan> Typed(string s,string id){var o=new List<Loan>();foreach(var l in Txt.Digits(s).Split(new[]{'\n','\r'},StringSplitOptions.RemoveEmptyEntries).Where(x=>x.Trim()!="")){var m=Regex.Match(l.Trim(),@"^([\d,]+)\s*(?:/=)?\s*(.*)$");decimal a;if(!m.Success||!decimal.TryParse(m.Groups[1].Value.Replace(",",""),out a)||a<=0)throw new AtlError("আগের লোনের লাইন বোঝা যাচ্ছে না: "+l);o.Add(new Loan{Id=id,Amount=a,Adj=m.Groups[2].Value.Trim()});}return o;}}
public class LoanForm{// EMP TYPE "Management" = 8, "Non Management" = 10, anything else = 0 (unknown)
 public static int EmiOf(string t){t=Regex.Replace((t??"").ToUpperInvariant(),"[^A-Z]","");return t=="MANAGEMENT"?8:t=="NONMANAGEMENT"?10:0;}
 public Person A,G;public List<Loan> Prev=new List<Loan>();public string Date="",Purpose="";public decimal? Amount,Monthly;public int Emi=10;public DateTime Today=DateTime.Today;
 public decimal Max{get{return Math.Round((A.Gross??0)*12*0.20m,0,MidpointRounding.AwayFromZero);}}
 static string N(decimal? d){return d==null?"":d.Value.ToString("#,##0",CultureInfo.InvariantCulture);}static string D(DateTime? d,string f){return d==null?"":d.Value.ToString(f,CultureInfo.InvariantCulture);}
 bool Running(Loan l){return l.Adj==null&&(l.End.Year*12+l.End.Month)>=(Today.Year*12+Today.Month);}
 public string Adj(Loan l){return l.Adj??D(l.End,"MMM-yyyy")+(Running(l)?" (Running)":"");}
 public Dictionary<string,string> Fields(){var o=new Dictionary<string,string>{{"ADATE",Date},{"ID",A.Id},{"NAME",A.Name},{"JOIN",D(A.Join,"dd-MMM-yy")},{"DESIG",A.Desig},{"DEPT",A.Dept},{"AMOUNT",N(Amount)},{"MONTHLY",N(Monthly)},{"PURPOSE",Purpose},{"GNAME",G==null?"":G.Name},{"GID",G==null?"":G.Id},{"GDESIG",G==null?"":G.Desig},{"GDEPT",G==null?"":G.Dept},{"GROSS",N(A.Gross)},{"MAX",N(Max)},{"T8",Emi==8?"\u2713":""},{"T10",Emi==10?"\u2713":""},{"COUNT",Prev.Count.ToString()}};
  var q=Prev.Skip(Math.Max(0,Prev.Count-4)).ToList();for(int i=0;i<4;i++){o["L"+(i+1)]=i<q.Count?N(q[i].Amount)+"/=":"";o["D"+(i+1)]=i<q.Count?Adj(q[i]):"";}return o;}
 public List<string> Notes(){var o=new List<string>();if(A.Join!=null&&A.Join.Value.AddYears(2)>Today)o.Add("চাকরি ২ বছর হয়নি (যোগদান "+D(A.Join,"dd-MMM-yyyy")+")।");if(Amount!=null&&Amount>Max)o.Add("আবেদনের পরিমাণ "+N(Amount)+", সর্বোচ্চ সীমা "+N(Max)+"।");
  if(Amount!=null&&Monthly!=null&&Monthly*Emi<Amount)o.Add("মাসে "+N(Monthly)+" করে "+Emi+" কিস্তিতে "+N(Monthly*Emi)+" হয়, লোন "+N(Amount)+"।");
  var l=Prev.Where(x=>x.Adj==null).OrderBy(x=>x.End).LastOrDefault();if(l!=null&&Running(l))o.Add("আগের লোন ("+N(l.Amount)+") এখনো চলছে, শেষ কিস্তি "+D(l.End,"MMM-yyyy")+"।");else if(l!=null&&l.End.AddYears(1)>Today)o.Add("আগের লোন শোধের পর ১ বছর হয়নি (শেষ কিস্তি "+D(l.End,"MMM-yyyy")+")।");
  if(Prev.Count>4)o.Add("আগের লোন "+Prev.Count+"টি, ফর্মে শেষ ৪টি বসেছে।");if(A.Active!=""&&A.Active!="Y")o.Add("আবেদনকারী ATL HR-এ Active নন।");if(G!=null&&G.Active!=""&&G.Active!="Y")o.Add("গ্যারান্টর ATL HR-এ Active নন।");return o;}
 public void Write(string tpl,string dst){if(!File.Exists(tpl))throw new AtlError("লোন ফর্মের নমুনা পাওয়া যায়নি: "+tpl);File.Copy(tpl,dst,false);var f=Fields();using(var z=ZipFile.Open(dst,ZipArchiveMode.Update)){var e=z.GetEntry("word/document.xml");string x;using(var r=new StreamReader(e.Open(),Encoding.UTF8))x=r.ReadToEnd();foreach(var k in f)x=x.Replace("{{"+k.Key+"}}",(k.Value??"").Replace("&","&amp;").Replace("<","&lt;").Replace(">","&gt;"));if(x.Contains("{{"))throw new AtlError("লোন ফর্মের নমুনায় অচেনা ঘর আছে।");e.Delete();var n=z.CreateEntry("word/document.xml");using(var w=new StreamWriter(n.Open(),new UTF8Encoding(false)))w.Write(x);}}
}
}
