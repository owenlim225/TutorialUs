// Recreate the local native build inputs. Network access is only used at build time.
const fs=require('node:fs');
const hash=require('node:crypto');
const {execFileSync}=require('node:child_process');
process.chdir(__dirname);
fs.mkdirSync('build',{recursive:true});
const inputs=[
    ['json.jar','https://maven-central.storage-download.googleapis.com/maven2/org/json/json/20250517/json-20250517.jar','3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796'],
    ['whisper.zip','https://codeload.github.com/ggml-org/whisper.cpp/zip/refs/tags/v1.8.3','18901a03ed093a2563cb101be345c155d40fb904528c03a1b12e4315a0497f1d'],
    ['ggml-tiny.bin','https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin','be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21'],
    ['whisper-license.txt','https://raw.githubusercontent.com/openai/whisper/main/LICENSE','b5d65a59060e68c4ff940e1eddfa6f94b2d68fdf58ed7f4dd57721c997e35e9d'],
    ['ocr.aar','https://jitpack.io/cz/adaptech/tesseract4android/tesseract4android/4.9.0/tesseract4android-4.9.0.aar','bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a'],
    ['eng.traineddata','https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/eng.traineddata','7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2'],
    ['ocr-license.txt','https://raw.githubusercontent.com/adaptech-cz/Tesseract4Android/master/LICENSE','c71d239df91726fc519c6eb72d318ec65820627232b2f796219e87dcf35d0ab4']
];
async function prepare(){
    for(const [name,url,expected] of inputs){
        const file='build/'+name;
        let bytes;
        if(fs.existsSync(file))bytes=fs.readFileSync(file);
        else{
            const response=await fetch(url);
            if(!response.ok)throw Error(name+' download failed: '+response.status);
            bytes=Buffer.from(await response.arrayBuffer());
        }
        if(hash.createHash('sha256').update(bytes).digest('hex')!==expected)throw Error('Digest mismatch: '+name);
        if(!fs.existsSync(file))fs.writeFileSync(file,bytes);
    }
    fs.mkdirSync('build/ocr',{recursive:true});
    execFileSync('tar.exe',['-xf','build/ocr.aar','-C','build/ocr','classes.jar','jni/arm64-v8a']);
    execFileSync('tar.exe',['-xf','build/whisper.zip','-C','build']);
    require('./native.cjs');
}
prepare().catch(error=>{console.error(error);process.exitCode=1;});
