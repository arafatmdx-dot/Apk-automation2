package com.arafat.multimuse;

/** The small scripts that the app runs inside a page. None of them presses or sends anything. */
final class Page {
    private Page() {}

    /**
     * Runs before the page's own code. Remembers the last files that the page made by itself (an Excel
     * file from a chat, for example) with their names, because the page forgets them right after the tap.
     */
    static final String KEEP_FILES =
        "(function(){if(window.__mmFiles)return;var B=new Map(),N=new Map(),F={out:null};"
        + "function keep(m,k,v){m.set(k,v);if(m.size>8)m.delete(m.keys().next().value);}"
        + "var make=URL.createObjectURL;URL.createObjectURL=function(b){var u=make.apply(URL,arguments);"
        + "if(b instanceof Blob)keep(B,u,b);return u;};"
        // The file is fetched a moment after the tap, so it must outlive a page that drops it at once.
        + "var drop=URL.revokeObjectURL;URL.revokeObjectURL=function(u){setTimeout(function(){drop.call(URL,u);},60000);};"
        + "function note(a){if(a&&a.download&&String(a.href).indexOf('blob:')===0)keep(N,a.href,a.download);}"
        + "var click=HTMLAnchorElement.prototype.click;"
        + "HTMLAnchorElement.prototype.click=function(){note(this);return click.apply(this,arguments);};"
        + "document.addEventListener('click',function(e){note(e.target&&e.target.closest?e.target.closest('a[download]'):null);},true);"
        + "F.info=function(u){var b=B.get(u);return b?[b.size,b.type||'',N.get(u)||'']:null;};"
        + "F.read=function(u,from,len){F.out=null;var r=new FileReader();"
        + "r.onload=function(){var s=String(r.result);F.out=s.slice(s.indexOf(',')+1);};"
        + "r.onerror=function(){F.out='!';};r.readAsDataURL(B.get(u).slice(from,from+len));};"
        + "Object.defineProperty(window,'__mmFiles',{value:F});})();";

    /** Newest reply's id, and the weekly limit when the page shows it. Returns [path, id, used %, reset]. */
    static final String STATUS =
        "(function(){var l=document.querySelectorAll('[data-message-role=\"assistant\"][data-message-id]'),"
        + "id=l.length?l[l.length-1].getAttribute('data-message-id'):'',used=-1,reset='';"
        + "try{var n=document.evaluate(\"//*[text()[contains(.,'Weekly limit') or contains(.,'weekly limit')]]\","
        + "document,null,9,null).singleNodeValue;"
        + "for(var i=0;n&&i<6&&used<0;i++,n=n.parentElement){"
        // Additional tokens have a percentage of their own, lower down.
        + "var t=(n.innerText||'').split(/additional/i)[0],m=t.match(/(\\d{1,3})\\s*%\\s*used/i);"
        + "if(m&&+m[1]<=100){used=+m[1];var r=t.match(/weekly\\s+limit\\s+resets?(?:\\s+on)?\\s+([^\\n]{1,40})/i);"
        + "if(r)reset=r[1].trim();}}}catch(e){}"
        + "return [location.pathname,id,used,reset];})()";
}
