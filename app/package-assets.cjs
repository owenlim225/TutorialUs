const fs=require('node:fs');
const crypto=require('node:crypto');
const path=require('node:path');
const out=__dirname+'/build';
function verify(file,hash){
    const actual=crypto.createHash('sha256').update(fs.readFileSync(out+'/'+file)).digest('hex');
    if(actual!==hash)throw Error('Unexpected contents of '+file);
}
module.exports=function(){
    verify('ocr.aar','bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a');
    verify('eng.traineddata','7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2');
    verify('ggml-tiny.bin','be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21');
    verify('whisper.zip','18901a03ed093a2563cb101be345c155d40fb904528c03a1b12e4315a0497f1d');
    fs.mkdirSync('module/lib/arm64-v8a',{recursive:true});
    fs.mkdirSync('module/assets',{recursive:true});
    fs.cpSync(out+'/ocr/jni/arm64-v8a','module/lib/arm64-v8a',{recursive:true});
    for(const name of ['eng.traineddata','ocr-license.txt'])fs.copyFileSync(out+'/'+name,'module/assets/'+name);
    fs.copyFileSync(out+'/arm/libtutorialus.so','module/lib/arm64-v8a/libtutorialus.so');
    fs.copyFileSync(out+'/ggml-tiny.bin','module/assets/tiny.bin');
    fs.copyFileSync(out+'/whisper.cpp-1.8.3/LICENSE','module/assets/whisper-cpp-LICENSE.txt');
    fs.copyFileSync(out+'/whisper-license.txt','module/assets/whisper-LICENSE.txt');
};
