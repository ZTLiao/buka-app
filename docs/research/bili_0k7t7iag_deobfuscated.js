/*
 * 哔哩轻小说移动站 /themes/zhmb/js/0k7t7iag.js 中
 * JIEQI_READER_RULES_BEGIN / END 块内的静态去混淆结果。
 * 由 tools/re/deobfuscate_0k7t7iag.js 还原：RC4+Base64 字符串表、
 * 数组旋转、算术表达式折叠后得到以下代码（语义等价，保留原始变量名）。
 *
 * 关键常量：
 *   seed = parseInt(ReadParams.chapterid, 10) * 872 + 255
 *   前 20 段固定，第 21 段起用 (seed * 9302 + 49397) % 233280 做 Fisher-Yates 洗牌
 *   hash(a, b) = (((a ^ (b + 193)) * 2654435761) ^ (... >>> 16)) >>> 0  (IEEE754 double)
 *   段落数 >= 20 时克隆 20 段并隐藏（position:absolute; transform:scale(0)）
 * 客户端实现见 app/src/main/java/com/buka/reborn/data/remote/bili/BiliChapterOrder.kt
 */
(function(){var _0x4af2f5=rp_4b1e90d6_0x23c0,_0x20f981=![];
function _0x43dacc(){if(_0x20f981)return;
_0x20f981=!![],_0x56489b(),_0x10f568();
}function _0x56489b(){var _0x222147=rp_4b1e90d6_0x23c0;
window["removeEventListener"]("scroll",_0x43dacc,{'passive':!![]}),window["removeEventListener"]('wheel',_0x43dacc,{'passive':!![]}),window["removeEventListener"]("touchmove",_0x43dacc,{'passive':!![]}),window["removeEventListener"]("keydown",_0x5dcdc9);
}function _0x5dcdc9(_0x1542b9){var _0x59aa55=rp_4b1e90d6_0x23c0,_0x4675c7=_0x1542b9&&_0x1542b9["key"];
if(_0x4675c7==="ArrowDown"||_0x4675c7==="ArrowUp"||_0x4675c7==="PageDown"||_0x4675c7==='PageUp'||_0x4675c7===" "||_0x4675c7==="End"||_0x4675c7==="Home")_0x43dacc();
}window["addEventListener"]("scroll",_0x43dacc,{'passive':!![]}),window["addEventListener"]("wheel",_0x43dacc,{'passive':!![]}),window["addEventListener"]("touchmove",_0x43dacc,{'passive':!![]}),window["addEventListener"]('keydown',_0x5dcdc9),setTimeout(_0x43dacc,0);
function _0x10f568(){var _0x306cc5=_0x4af2f5,_0x46ac25=typeof ReadParams!=='undefined'&&ReadParams["chapterid"]?parseInt(ReadParams["chapterid"],10):null;
if(!_0x46ac25)return;
var _0x4b5d52=document['querySelector']("#acontent");
if(!_0x4b5d52)return;
var _0x2a7789=Array["prototype"]["slice"]["call"](_0x4b5d52["childNodes"]),_0x340e3a=[];
for(var _0x1cccb1=0;
_0x1cccb1<_0x2a7789["length"];
_0x1cccb1++){var _0x5d605c=_0x2a7789[_0x1cccb1];
if(_0x5d605c["nodeType"]===1&&_0x5d605c["tagName"]["toLowerCase"]()==='p'&&_0x5d605c["innerHTML"]["replace"](/\s+/g,'')["length"]>0)_0x340e3a["push"]({'node':_0x5d605c,'idx':_0x1cccb1});
}var _0x4e821f=_0x340e3a["length"];
if(!_0x4e821f)return;
var _0x55a5d1=20;
function _0x4bb788(_0x176ace,_0x86c33d){var _0x2f15e5=_0x306cc5;
_0x86c33d=Number(_0x86c33d);
for(var _0xc9187e=_0x176ace["length"]-(1);
_0xc9187e>0;
_0xc9187e--){_0x86c33d=(_0x86c33d*(9302)+(49397))%(233280);
var _0x15d7fc=Math["floor"](_0x86c33d/(233280)*(_0xc9187e+(1))),_0x29dfdb=_0x176ace[_0xc9187e];
_0x176ace[_0xc9187e]=_0x176ace[_0x15d7fc],_0x176ace[_0x15d7fc]=_0x29dfdb;
}return _0x176ace;
}var _0x1ffd3a=Number(_0x46ac25)*(872)+(255),_0x323959=[];
if(_0x4e821f>_0x55a5d1){var _0x28afdd=[],_0x43a0eb=[];
for(var _0x1cccb1=0;
_0x1cccb1<_0x4e821f;
_0x1cccb1++)(_0x1cccb1<_0x55a5d1?_0x28afdd:_0x43a0eb)["push"](_0x1cccb1);
_0x4bb788(_0x43a0eb,_0x1ffd3a),_0x323959=_0x28afdd["concat"](_0x43a0eb);
}else{for(var _0x1cccb1=0;
_0x1cccb1<_0x4e821f;
_0x1cccb1++)_0x323959["push"](_0x1cccb1);
}var _0xf161c8=[];
for(var _0x1cccb1=0;
_0x1cccb1<_0x4e821f;
_0x1cccb1++)_0xf161c8[_0x323959[_0x1cccb1]]=_0x340e3a[_0x1cccb1]["node"];
var _0x21cd4f=0;
for(var _0x1cccb1=0;
_0x1cccb1<_0x2a7789["length"];
_0x1cccb1++){var _0x5d605c=_0x2a7789[_0x1cccb1];
if(_0x5d605c["nodeType"]===1&&_0x5d605c["tagName"]["toLowerCase"]()==='p'&&_0x5d605c["innerHTML"]["replace"](/\s+/g,'')["length"]>0)_0x2a7789[_0x1cccb1]=_0xf161c8[_0x21cd4f++];
}_0x4b5d52["innerHTML"]='';
for(var _0x1cccb1=0;
_0x1cccb1<_0x2a7789["length"];
_0x1cccb1++)if(_0x2a7789[_0x1cccb1])_0x4b5d52["appendChild"](_0x2a7789[_0x1cccb1]);
var _0x5811df=Array["prototype"]['slice']["call"](_0x4b5d52['querySelectorAll']('p'));
if(!_0x5811df["length"])return;
function _0x2ce29(_0x11f86d,_0x54ebb6){_0x11f86d=Number(_0x11f86d)||0,_0x54ebb6=Number(_0x54ebb6)||0;
var _0x529815=(_0x11f86d^_0x54ebb6+(193))*(2654435761);
return _0x529815=(_0x529815^_0x529815>>>16)>>>0,_0x529815;
}function _0x2df28a(_0x33a055,_0x1b4ab6){return'k'+_0x2ce29(_0x33a055,_0x1b4ab6);
}for(var _0x1cccb1=0;
_0x1cccb1<_0x5811df["length"];
_0x1cccb1++)_0x5811df[_0x1cccb1]["setAttribute"]("data-"+_0x2df28a(_0x1ffd3a,_0x1cccb1),'');
var _0x5cc0d7=20,_0x4e8a9e=[];
if(_0x5811df["length"]>=_0x5cc0d7){for(var _0x1cccb1=0;
_0x1cccb1<_0x5cc0d7;
_0x1cccb1++){var _0xe019ac=_0x2ce29(_0x1ffd3a,_0x1cccb1+_0x4e821f*(10007))%_0x5811df['length'],_0x3ad5b7=document["createElement"]('p');
_0x3ad5b7["innerHTML"]=_0x5811df[_0xe019ac]["innerHTML"],_0x3ad5b7["setAttribute"]("data-"+_0x2df28a(_0x1ffd3a,_0x1cccb1+_0x4e821f),''),_0x4e8a9e["push"](_0x3ad5b7);
}for(var _0x1cccb1=0;
_0x1cccb1<_0x4e8a9e["length"];
_0x1cccb1++){var _0x12ed6e=_0x2ce29(_0x1ffd3a,_0x1cccb1+_0x4e821f*(777))%(_0x4b5d52["children"]["length"]+(1));
_0x4b5d52['insertBefore'](_0x4e8a9e[_0x1cccb1],_0x4b5d52["children"][_0x12ed6e]);
}var _0x475bd9=document["createElement"]("style");
document["head"]["appendChild"](_0x475bd9);
for(var _0x1cccb1=0;
_0x1cccb1<_0x4e8a9e["length"];
_0x1cccb1++){var _0x11190b=_0x4e8a9e[_0x1cccb1]["attributes"],_0xd0337d=null;
for(var _0x21699e=0;
_0x21699e<_0x11190b["length"];
_0x21699e++){var _0x12c337=_0x11190b[_0x21699e]["name"];
if(_0x12c337["indexOf"]("data-k")===0){_0xd0337d=_0x12c337;
break;
}}if(!_0xd0337d)continue;
var _0x10d985="#acontent"+" p["+_0xd0337d+"]{position:absolute;
transform:scale(0);
}";
try{_0x475bd9["sheet"]["insertRule"](_0x10d985,_0x475bd9["sheet"]["cssRules"]['length']);
}catch(_0x1fde1b){_0x475bd9["appendChild"](document["createTextNode"](_0x10d985));
}}}}}()));
})();

